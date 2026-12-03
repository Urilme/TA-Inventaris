#!/usr/bin/env python3
"""
Tahap 2 — Validator dataset dummy (OFFLINE). Memeriksa aturan A–F pada seed_dataset.json,
independen dari generator (replay stok dihitung ulang dari nol). Membandingkan juga terhadap
backup terakhir untuk memastikan tidak ada ID/email yang bentrok dengan data yang sudah ada.

Keluar dengan kode 0 bila semua lolos, 1 bila ada pelanggaran.

Pakai: python scripts/validate_seed.py
"""
import argparse
import glob
import json
import os
import re
import time
from datetime import datetime, timezone

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATASET_PATH = os.path.join(ROOT, "scripts", "seed_dataset.json")

KATEGORI_VALID = {"alat", "bahan", "scaffolding"}
KONDISI_VALID = {"BAIK", "RUSAK_RINGAN", "RUSAK_BERAT"}
STATUS_VALID = {"IN_TRANSIT", "SELESAI", "DIBATALKAN"}
SKU_RE = re.compile(r"^SKU-[0-9A-F]{8}$")

problems = []
notes = []


def check(cond, msg):
    if not cond:
        problems.append(msg)
    return cond


def load(path):
    with open(path, encoding="utf-8") as f:
        ds = json.load(f)
    files = sorted(glob.glob(os.path.join(ROOT, "backup", "firestore_backup_*.json")))
    with open(files[-1], encoding="utf-8") as f:
        backup = json.load(f)
    return ds, backup, os.path.relpath(files[-1], ROOT)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("path", nargs="?", default=DATASET_PATH,
                    help="berkas dataset (default seed_dataset.json)")
    ap.add_argument("--live", action="store_true",
                    help="mode verifikasi data yang sudah tersimpan (server_timestamp harus ADA & baru)")
    args = ap.parse_args()
    LIVE = args.live
    ds, backup, backup_name = load(args.path)
    proyek_ids = {p["fields"].get("id_proyek", p["id"]) for p in backup["proyek"]}
    proyek_nama_to_id = {p["fields"].get("nama_proyek", ""): p["fields"].get("id_proyek", p["id"])
                         for p in backup["proyek"]}
    proyek_names = set(proyek_nama_to_id)

    exist_sku = {k["id"] for k in backup["katalog"]}
    exist_doc_ids = {m["id"] for m in backup["mutasi"]} | {t["id"] for t in backup["transfer"]}
    exist_emails = {u["fields"].get("email", "").lower() for u in backup["users"] if u["fields"].get("email")}

    mandor = ds["mandor"]
    katalog = ds["katalog"]
    mutasi = ds["mutasi"]
    transfer = ds["transfer"]

    # peta bantu
    kat_by_sku = {k["sku_id"]: k for k in katalog}
    sku_by_pid_nama = {(k["id_proyek"], k["nama_barang"]): k["sku_id"] for k in katalog}
    mandor_pid = {m["username"]: m["id_proyek"] for m in mandor}

    # ---------- A. MANDOR ----------
    check(len(mandor) == 8, f"A: jumlah mandor = {len(mandor)} (harus 8)")
    dist = {}
    for m in mandor:
        dist[m["id_proyek"]] = dist.get(m["id_proyek"], 0) + 1
    check(sorted(dist.values(), reverse=True) == [3, 2, 2, 1],
          f"A: sebaran mandor per proyek = {dist} (harus 3/2/2/1)")
    unames = [m["username"] for m in mandor]
    check(len(set(unames)) == len(unames), "A: username duplikat")
    for m in mandor:
        u = m["username"]
        check(u == u.lower() and "@" not in u and not re.search(r"\s", u),
              f"A: username '{u}' harus huruf kecil tanpa '@'/spasi")
        check(m["id_proyek"] in proyek_ids, f"A: id_proyek {m['id_proyek']} tak ada di registry")
        check(m.get("nama_proyek") == next((p["fields"]["nama_proyek"] for p in backup["proyek"]
              if p["fields"].get("id_proyek", p["id"]) == m["id_proyek"]), None),
              f"A: nama_proyek mandor {u} tak cocok registry")
        check("email" not in m, f"A: mandor {u} tidak boleh punya field email")
        check(f"{u}@skn.app" not in exist_emails, f"A: email sintetis {u}@skn.app bentrok akun lama")

    # ---------- B. KATALOG ----------
    per_pid = {}
    for k in katalog:
        per_pid[k["id_proyek"]] = per_pid.get(k["id_proyek"], 0) + 1
    for pid, n in per_pid.items():
        check(8 <= n <= 12, f"B: katalog proyek {pid} = {n} (harus 8–12)")
    seen_sku = set()
    for k in katalog:
        s = k["sku_id"]
        check(SKU_RE.match(s), f"B: format sku_id salah: {s}")
        check(s not in seen_sku, f"B: sku_id duplikat dalam dataset: {s}")
        seen_sku.add(s)
        check(s not in exist_sku, f"B: sku_id {s} bentrok dgn katalog lama")
        check(k["kategori"] in KATEGORI_VALID, f"B: kategori tak sah: {k['kategori']}")
        check(bool(k["satuan"]), f"B: satuan kosong pada {s}")
        check(k["id_proyek"] in proyek_ids, f"B: id_proyek {k['id_proyek']} tak ada")
        check(isinstance(k["stok_lokal"], int) and k["stok_lokal"] >= 0, f"B: stok_lokal invalid {s}")
        check(isinstance(k["stok_minimum"], int) and k["stok_minimum"] >= 0, f"B: stok_minimum invalid {s}")
    warn = [k["sku_id"] for k in katalog if k["stok_minimum"] > 0 and k["stok_lokal"] <= k["stok_minimum"] * 1.5]
    check(len(warn) >= 1, "B: tidak ada barang yang memicu peringatan stok (butuh beberapa)")
    notes.append(f"B: barang memicu peringatan stok = {len(warn)}")

    # ---------- C. MUTASI ----------
    check(80 <= len(mutasi) <= 120, f"C: jumlah mutasi = {len(mutasi)} (harus 80–120)")
    now_ms = int(time.time() * 1000)
    floor_ms = now_ms - 61 * 24 * 3600 * 1000
    seen_ids = set()
    from datetime import datetime, timezone, timedelta
    wib = timezone(timedelta(hours=7))
    for m in mutasi:
        i = m["id_transaksi"]
        check(i not in seen_ids and i not in exist_doc_ids, f"C: id_transaksi bentrok/duplikat: {i}")
        seen_ids.add(i)
        k = kat_by_sku.get(m["sku_id"])
        check(k is not None, f"C: sku_id {m['sku_id']} tak ada di katalog dataset")
        if k:
            check(k["id_proyek"] == m["id_proyek"],
                  f"C: FK proyek — mutasi {i} sku proyek {k['id_proyek']} ≠ mutasi {m['id_proyek']}")
            kat = k["kategori"]
            if kat == "alat":
                check(m["kondisi_barang"] in KONDISI_VALID,
                      f"C: kondisi_barang wajib utk alat pada {i} (={m['kondisi_barang']})")
            else:
                check(m["kondisi_barang"] is None,
                      f"C: kondisi_barang harus null utk {kat} pada {i}")
        check(m["jenis_mutasi"] in ("CHECK_IN", "CHECK_OUT"), f"C: jenis_mutasi tak sah {i}")
        check(isinstance(m["jumlah"], int) and m["jumlah"] >= 1, f"C: jumlah invalid {i}")
        if m["jenis_mutasi"] == "CHECK_OUT":
            check(bool(m["lokasi_penggunaan"].strip()), f"C: lokasi wajib utk CHECK_OUT {i}")
        check(m["id_proyek"] in proyek_ids, f"C: id_proyek mutasi tak ada {i}")
        check(mandor_pid.get(m["mandor_ref"]) == m["id_proyek"],
              f"C: mandor_ref {m['mandor_ref']} bukan mandor proyek {m['id_proyek']} ({i})")
        ts = m["local_timestamp"]
        check(floor_ms <= ts <= now_ms, f"C: local_timestamp di luar 60 hari ({i})")
        hr = datetime.fromtimestamp(ts / 1000, wib).hour
        check(7 <= hr <= 17, f"C: jam kerja tidak wajar ({hr}:00 WIB) pada {i}")
        check(m["sync_status"] == "SYNCED", f"C: sync_status bukan SYNCED {i}")

    # ---------- D. TRANSFER ----------
    check(10 <= len(transfer) <= 15, f"D: jumlah transfer = {len(transfer)} (harus 10–15)")
    seen_t = set()
    for t in transfer:
        i = t["id_transfer"]
        check(i not in seen_t and i not in exist_doc_ids, f"D: id_transfer bentrok/duplikat: {i}")
        seen_t.add(i)
        check(t["proyek_asal"] != t["proyek_tujuan"], f"D: asal==tujuan pada {i}")
        check(t["proyek_asal"] in proyek_names, f"D: proyek_asal '{t['proyek_asal']}' tak ada di registry ({i})")
        check(t["proyek_tujuan"] in proyek_names, f"D: proyek_tujuan '{t['proyek_tujuan']}' tak ada di registry ({i})")
        check(t["status_transfer"] in STATUS_VALID, f"D: status tak sah {i}")
        # snapshot cocok barang asal
        asal_pid = proyek_nama_to_id.get(t["proyek_asal"])
        src_sku = sku_by_pid_nama.get((asal_pid, t["nama_barang"]))
        check(src_sku == t["sku_id"], f"D: sku_id transfer tak cocok barang asal ({i})")
        if src_sku:
            ksrc = kat_by_sku[src_sku]
            check(ksrc["kategori"] == t["kategori"] and ksrc["satuan"] == t["satuan"],
                  f"D: snapshot kategori/satuan tak cocok barang asal ({i})")
        check(isinstance(t["jumlah"], int) and t["jumlah"] >= 1, f"D: jumlah invalid {i}")
        check(t["sync_status"] == "SYNCED", f"D: sync_status bukan SYNCED {i}")
        check(mandor_pid.get(t["mandor_ref"]) == asal_pid,
              f"D: mandor_ref {t['mandor_ref']} bukan mandor proyek asal ({i})")
        if t["status_transfer"] == "SELESAI":
            tujuan_pid = proyek_nama_to_id.get(t["proyek_tujuan"])
            check((tujuan_pid, t["nama_barang"]) in sku_by_pid_nama,
                  f"D: transfer SELESAI {i} — proyek tujuan tak punya barang '{t['nama_barang']}'")

    # ---------- E. REPLAY STOK KRONOLOGIS (dari 0) ----------
    events = []
    for m in mutasi:
        events.append((m["local_timestamp"], m["sku_id"],
                       m["jumlah"] if m["jenis_mutasi"] == "CHECK_IN" else -m["jumlah"]))
    for t in transfer:
        if t["status_transfer"] in ("IN_TRANSIT", "SELESAI"):
            events.append((t["local_timestamp"], t["sku_id"], -t["jumlah"]))
        if t["status_transfer"] == "SELESAI":
            tujuan_pid = proyek_nama_to_id.get(t["proyek_tujuan"])
            dst = sku_by_pid_nama.get((tujuan_pid, t["nama_barang"]))
            if dst:
                events.append((t["local_timestamp"], dst, t["jumlah"]))
    run = {k["sku_id"]: 0 for k in katalog}
    neg = []
    for ts, sku, delta in sorted(events, key=lambda e: e[0]):
        run[sku] = run.get(sku, 0) + delta
        if run[sku] < 0:
            neg.append(sku)
    check(not neg, f"E: stok negatif saat replay pada: {sorted(set(neg))}")
    mismatch = [s for k in katalog for s in [k["sku_id"]] if run.get(s, 0) != k["stok_lokal"]]
    check(not mismatch, f"E: stok akhir replay ≠ katalog.stok_lokal pada: {mismatch[:10]}")

    # ---------- F. FIELD SINKRONISASI ----------
    now = datetime.now(timezone.utc)
    for coll_name, rows, idk in (("katalog", katalog, "sku_id"), ("mutasi", mutasi, "id_transaksi"),
                                 ("transfer", transfer, "id_transfer")):
        for r in rows:
            check(r.get("sync_status") == "SYNCED", f"F: sync_status bukan SYNCED di {coll_name}/{r[idk]}")
            check(bool(r.get("mandor_ref")), f"F: mandor_ref kosong (utk resolve updated_by) {coll_name}/{r[idk]}")
            if not LIVE:
                # Sebelum tulis: server_timestamp HARUS belum ada (di-set REQUEST_TIME saat menulis).
                check("server_timestamp" not in r,
                      f"F: server_timestamp TIDAK boleh ada di dataset (di-set REQUEST_TIME saat tulis) {coll_name}/{r[idk]}")
            else:
                # Setelah tulis (live): server_timestamp harus ADA, terbaru (bukan 60 hari lalu), updated_by terisi.
                svt = r.get("server_timestamp")
                ok_svt = False
                if isinstance(svt, str) and svt:
                    try:
                        dt = datetime.fromisoformat(svt.replace("Z", "+00:00"))
                        ok_svt = abs((now - dt).total_seconds()) <= 3 * 3600  # dalam 3 jam terakhir
                    except ValueError:
                        ok_svt = False
                check(ok_svt, f"F(live): server_timestamp tidak ada/terlalu lama di {coll_name}/{r[idk]} (={svt})")
                check(bool(r.get("updated_by")), f"F(live): updated_by kosong di {coll_name}/{r[idk]}")
                if coll_name == "mutasi":
                    check(bool(r.get("id_mandor")), f"F(live): id_mandor kosong di mutasi/{r[idk]}")

    # ---------- HASIL ----------
    print(f"Backup pembanding: {backup_name}")
    print(f"Dataset          : {os.path.relpath(DATASET_PATH, ROOT)}\n")
    for n in notes:
        print("  •", n)
    print()
    if problems:
        print(f"❌ GAGAL — {len(problems)} pelanggaran:")
        for p in problems:
            print("   -", p)
        raise SystemExit(1)
    print("✅ LULUS — semua aturan A–F terpenuhi.")
    print(f"   mandor={len(mandor)} katalog={len(katalog)} mutasi={len(mutasi)} transfer={len(transfer)}")


if __name__ == "__main__":
    main()
