#!/usr/bin/env python3
"""
Tahap 2 — Pembangkit dataset dummy realistis (OFFLINE, tidak menyentuh Firestore).

Menghasilkan:
  - scripts/seed_dataset.json        : dataset lengkap (katalog, mutasi, transfer, profil mandor)
  - scripts/dummy_accounts.local.json: username + password 8 mandor (GITIGNORED, rahasia)

Prinsip:
  * Hanya MENAMBAH; memakai 4 proyek yang sudah ada (tidak membuat proyek baru).
  * server_timestamp TIDAK ditulis di sini — di-set REQUEST_TIME saat penulisan (Tahap 3).
  * id_mandor/updated_by belum diketahui (uid Auth baru ada di Tahap 3), jadi tiap dokumen
    menyimpan "mandor_ref" (username) yang di-resolve ke uid saat menulis.
  * Stok akhir dihitung dgn replay kronologis dari 0 (kejadian pertama tiap barang = CHECK_IN),
    dijamin tidak pernah negatif. Rumus stok = aturan E pada instruksi.

Pakai:
  python scripts/seed_dummy_realistis.py            # gagal bila file sudah ada
  python scripts/seed_dummy_realistis.py --force    # timpa
"""
import argparse
import glob
import json
import math
import os
import random
import secrets
import string
import uuid
from datetime import datetime, timedelta, timezone

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCRIPTS = os.path.join(ROOT, "scripts")
DATASET_PATH = os.path.join(SCRIPTS, "seed_dataset.json")
ACCOUNTS_PATH = os.path.join(SCRIPTS, "dummy_accounts.local.json")
WIB = timezone(timedelta(hours=7))

# ---------------------------------------------------------------------------
# Definisi tetap
# ---------------------------------------------------------------------------
MANDORS = [
    ("slamet", "Slamet Riyadi", "PRJ-001"),
    ("agus", "Agus Salim", "PRJ-001"),
    ("bambang", "Bambang Prasetyo", "PRJ-001"),
    ("dedi", "Dedi Kurniawan", "PRJ-002"),
    ("eko", "Eko Wahyudi", "PRJ-002"),
    ("fajar", "Fajar Nugroho", "PRJ-003"),
    ("hendra", "Hendra Gunawan", "PRJ-003"),
    ("rudi", "Rudi Hartono", "PRJ-004"),
]

# kategori & satuan kanonik per nama barang
KATEGORI = {
    "Bor Listrik Bosch GSB 550": "alat", "Gerinda Tangan Makita 9553B": "alat",
    "Mesin Molen 350 L": "alat", "Vibrator Beton": "alat", "Genset 5 kVA": "alat",
    "Total Station Topcon": "alat", "Jack Hammer": "alat", "Mesin Las Inverter": "alat",
    "Semen Portland 50 kg": "bahan", "Besi Beton Ulir D13": "bahan", "Pasir Beton": "bahan",
    "Batu Split 1/2": "bahan", "Bata Ringan": "bahan", "Kawat Bendrat": "bahan",
    "Triplek 12 mm": "bahan", "Paku 7 cm": "bahan",
    "Main Frame 190 cm": "scaffolding", "Ladder Frame 90 cm": "scaffolding",
    "Cross Brace 220 cm": "scaffolding", "Jack Base 60 cm": "scaffolding",
    "U-Head Jack 60 cm": "scaffolding", "Catwalk": "scaffolding", "Joint Pin": "scaffolding",
}
SATUAN = {
    "Bor Listrik Bosch GSB 550": "unit", "Gerinda Tangan Makita 9553B": "unit",
    "Mesin Molen 350 L": "unit", "Vibrator Beton": "unit", "Genset 5 kVA": "unit",
    "Total Station Topcon": "unit", "Jack Hammer": "unit", "Mesin Las Inverter": "unit",
    "Semen Portland 50 kg": "sak", "Besi Beton Ulir D13": "batang", "Pasir Beton": "m³",
    "Batu Split 1/2": "m³", "Bata Ringan": "m³", "Kawat Bendrat": "kg",
    "Triplek 12 mm": "lembar", "Paku 7 cm": "kg",
    "Main Frame 190 cm": "set", "Ladder Frame 90 cm": "set", "Cross Brace 220 cm": "unit",
    "Jack Base 60 cm": "unit", "U-Head Jack 60 cm": "unit", "Catwalk": "unit", "Joint Pin": "set",
}
# 10 barang / proyek. Sebagian nama sengaja sama lintas proyek agar transfer SELESAI cocok.
CATALOG_PLAN = {
    "PRJ-001": [
        "Bor Listrik Bosch GSB 550", "Gerinda Tangan Makita 9553B", "Mesin Molen 350 L", "Genset 5 kVA",
        "Semen Portland 50 kg", "Besi Beton Ulir D13", "Pasir Beton",
        "Main Frame 190 cm", "Cross Brace 220 cm", "Jack Base 60 cm",
    ],
    "PRJ-002": [
        "Bor Listrik Bosch GSB 550", "Vibrator Beton", "Mesin Las Inverter", "Genset 5 kVA",
        "Semen Portland 50 kg", "Batu Split 1/2", "Kawat Bendrat",
        "Main Frame 190 cm", "Ladder Frame 90 cm", "U-Head Jack 60 cm",
    ],
    "PRJ-003": [
        "Gerinda Tangan Makita 9553B", "Total Station Topcon", "Jack Hammer", "Genset 5 kVA",
        "Semen Portland 50 kg", "Bata Ringan", "Triplek 12 mm",
        "Main Frame 190 cm", "Cross Brace 220 cm", "Catwalk",
    ],
    "PRJ-004": [
        "Bor Listrik Bosch GSB 550", "Mesin Molen 350 L", "Genset 5 kVA",
        "Semen Portland 50 kg", "Pasir Beton", "Paku 7 cm", "Besi Beton Ulir D13",
        "Main Frame 190 cm", "Jack Base 60 cm", "Joint Pin",
    ],
}

LOKASI_POOL = [
    "Lantai 3 Area Cor", "Pier P2", "Bekisting Zona B", "Basement Ramp", "Area Girder",
    "Lantai 2 Struktur", "Abutment A1", "Deck Segment 4", "Zona Pile Cap", "Bentang Utama",
]
CATATAN_POOL = [
    None, None, None, "Kedatangan dari supplier", "Untuk pekerjaan struktur",
    "Perlu pengecekan berkala", "Sisa material proyek", None, "Dipakai shift malam",
]
KONDISI_POOL = ["BAIK", "BAIK", "BAIK", "BAIK", "RUSAK_RINGAN", "RUSAK_BERAT"]  # dominan BAIK


def latest_backup():
    files = sorted(glob.glob(os.path.join(ROOT, "backup", "firestore_backup_*.json")))
    if not files:
        raise SystemExit("ERROR: backup belum ada. Jalankan scripts/inventory_firestore.py dulu.")
    with open(files[-1], encoding="utf-8") as f:
        return json.load(f), os.path.relpath(files[-1], ROOT)


def new_sku(existing):
    while True:
        sid = "SKU-" + uuid.uuid4().hex[:8].upper()
        if sid not in existing:
            existing.add(sid)
            return sid


def new_uuid(existing):
    while True:
        u = str(uuid.uuid4())
        if u not in existing:
            existing.add(u)
            return u


def rand_ts_ms(rng, day_from, day_to):
    """Epoch ms acak, [day_from..day_to] hari lalu, jam kerja 07:00-16:59 WIB."""
    day = rng.randint(day_to, day_from)
    base = datetime.now(WIB) - timedelta(days=day)
    dt = base.replace(hour=rng.randint(7, 16), minute=rng.randint(0, 59),
                      second=rng.randint(0, 59), microsecond=0)
    return int(dt.timestamp() * 1000)


def gen_password():
    alphabet = string.ascii_letters + string.digits
    return "Skn!" + "".join(secrets.choice(alphabet) for _ in range(12))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--force", action="store_true", help="timpa file yang sudah ada")
    ap.add_argument("--seed", type=int, default=20260929)
    args = ap.parse_args()

    for p in (DATASET_PATH, ACCOUNTS_PATH):
        if os.path.exists(p) and not args.force:
            raise SystemExit(f"ERROR: {os.path.relpath(p, ROOT)} sudah ada. Pakai --force untuk menimpa.")

    rng = random.Random(args.seed)
    backup, backup_name = latest_backup()

    # Registry proyek (id -> nama) dari data nyata
    proyek_nama = {p["fields"].get("id_proyek", p["id"]): p["fields"].get("nama_proyek", "")
                   for p in backup["proyek"]}
    nama_to_pid = {v: k for k, v in proyek_nama.items()}
    for pid in CATALOG_PLAN:
        if pid not in proyek_nama:
            raise SystemExit(f"ERROR: proyek {pid} tidak ada di registry — perlu ditinjau.")

    # Kumpulan ID/email eksisting untuk cegah tabrakan
    existing_sku = {k["id"] for k in backup["katalog"]}
    existing_ids = {m["id"] for m in backup["mutasi"]} | {t["id"] for t in backup["transfer"]}
    existing_emails = {u["fields"].get("email", "").lower() for u in backup["users"] if u["fields"].get("email")}

    mandors_by_pid = {}
    for uname, nama, pid in MANDORS:
        mandors_by_pid.setdefault(pid, []).append(uname)
    nama_by_ref = {uname: nama for uname, nama, _ in MANDORS}

    # ---- Akun mandor (profil + password) ----
    mandor_docs, accounts = [], []
    for uname, nama, pid in MANDORS:
        email = f"{uname}@skn.app"
        if email in existing_emails:
            raise SystemExit(f"ERROR: email sintetis {email} bentrok dgn akun lama — ganti username.")
        mandor_docs.append({"username": uname, "nama": nama,
                            "id_proyek": pid, "nama_proyek": proyek_nama[pid]})
        accounts.append({"username": uname, "email": email, "password": gen_password(),
                         "nama": nama, "id_proyek": pid, "nama_proyek": proyek_nama[pid]})

    # ---- Katalog (sku per (proyek,nama)) ----
    sku_of = {}          # (pid, nama) -> sku
    katalog = []
    for pid, names in CATALOG_PLAN.items():
        for nama in names:
            sid = new_sku(existing_sku)
            sku_of[(pid, nama)] = sid
            katalog.append({
                "sku_id": sid, "kategori": KATEGORI[nama], "nama_barang": nama,
                "satuan": SATUAN[nama], "id_proyek": pid,
                "stok_lokal": 0, "stok_minimum": 0,  # diisi setelah replay
                "local_timestamp": rand_ts_ms(rng, 6, 1), "sync_status": "SYNCED",
                "mandor_ref": mandors_by_pid[pid][0],
            })
    kat_by_sku = {k["sku_id"]: k for k in katalog}

    def base_qty(kat):
        return {"alat": rng.randint(4, 12), "bahan": rng.randint(60, 200),
                "scaffolding": rng.randint(30, 120)}[kat]

    def in_qty(kat):
        return {"alat": rng.randint(2, 8), "bahan": rng.randint(20, 100),
                "scaffolding": rng.randint(10, 50)}[kat]

    def out_cap(kat):
        return {"alat": 3, "bahan": 40, "scaffolding": 25}[kat]

    # ---- Mutasi (per barang, kronologis, non-negatif) ----
    mutasi = []
    for k in katalog:
        pid, nama, kat, sku = k["id_proyek"], k["nama_barang"], k["kategori"], k["sku_id"]
        # timestamps: 1 base (hari 60..50) + 1-2 lanjutan (hari 49..7), urut naik
        ts_list = [rand_ts_ms(rng, 60, 50)]
        for _ in range(rng.randint(1, 2)):
            ts_list.append(rand_ts_ms(rng, 49, 7))
        ts_list.sort()
        running = 0
        for idx, ts in enumerate(ts_list):
            ref = rng.choice(mandors_by_pid[pid])
            if idx == 0 or running == 0 or rng.random() < 0.45:
                jenis, jumlah = "CHECK_IN", (base_qty(kat) if idx == 0 else in_qty(kat))
                running += jumlah
                lokasi, catatan = "", rng.choice(CATATAN_POOL)
            else:
                jumlah = rng.randint(1, min(running, out_cap(kat)))
                jenis, running = "CHECK_OUT", running - jumlah
                lokasi, catatan = rng.choice(LOKASI_POOL), rng.choice(CATATAN_POOL)
            mutasi.append({
                "id_transaksi": new_uuid(existing_ids), "sku_id": sku, "id_proyek": pid,
                "jenis_mutasi": jenis, "jumlah": jumlah,
                "kondisi_barang": (rng.choice(KONDISI_POOL) if kat == "alat" else None),
                "lokasi_penggunaan": lokasi, "penanggungjawab": nama_by_ref[ref],
                "catatan": catatan, "local_timestamp": ts, "sync_status": "SYNCED",
                "mandor_ref": ref,
            })

    # stok setelah mutasi saja (untuk alokasi transfer)
    avail = {k["sku_id"]: 0 for k in katalog}
    for m in sorted(mutasi, key=lambda x: x["local_timestamp"]):
        avail[m["sku_id"]] += m["jumlah"] if m["jenis_mutasi"] == "CHECK_IN" else -m["jumlah"]

    # ---- Transfer (12): nama sama lintas ≥2 proyek ----
    shared = {}   # nama -> [pid,...]
    for pid, names in CATALOG_PLAN.items():
        for nama in names:
            shared.setdefault(nama, []).append(pid)
    shared_names = [n for n, ps in shared.items() if len(ps) >= 2]

    def trf_qty(kat):
        return {"alat": rng.randint(1, 3), "bahan": rng.randint(5, 30),
                "scaffolding": rng.randint(3, 15)}[kat]

    # 4 SELESAI + 4 IN_TRANSIT (butuh stok) dulu, lalu 4 DIBATALKAN (tanpa efek stok)
    status_plan = ["SELESAI"] * 4 + ["IN_TRANSIT"] * 4 + ["DIBATALKAN"] * 4
    transfer = []
    for status in status_plan:
        nama = rng.choice(shared_names)
        ps = shared[nama][:]
        rng.shuffle(ps)
        asal_pid, tujuan_pid = ps[0], ps[1]
        kat = KATEGORI[nama]
        src = sku_of[(asal_pid, nama)]
        dst = sku_of[(tujuan_pid, nama)]
        desired = trf_qty(kat)
        st = status
        if st in ("SELESAI", "IN_TRANSIT"):
            jumlah = min(desired, avail[src])
            if jumlah < 1:
                st, jumlah = "DIBATALKAN", rng.randint(1, 3)   # stok tak cukup → batal (tanpa efek)
            else:
                avail[src] -= jumlah
                if st == "SELESAI":
                    avail[dst] += jumlah
        else:
            jumlah = rng.randint(1, 3)
        transfer.append({
            "id_transfer": new_uuid(existing_ids), "sku_id": src,
            "nama_barang": nama, "kategori": kat, "satuan": SATUAN[nama],
            "proyek_asal": proyek_nama[asal_pid], "proyek_tujuan": proyek_nama[tujuan_pid],
            "jumlah": jumlah, "status_transfer": st,
            "local_timestamp": rand_ts_ms(rng, 6, 1), "sync_status": "SYNCED",
            "mandor_ref": rng.choice(mandors_by_pid[asal_pid]),
        })

    # ---- Stok akhir: replay penuh (mutasi + transfer), model = validator ----
    final = {k["sku_id"]: 0 for k in katalog}
    events = [(m["local_timestamp"], m["sku_id"],
               m["jumlah"] if m["jenis_mutasi"] == "CHECK_IN" else -m["jumlah"]) for m in mutasi]
    for t in transfer:
        if t["status_transfer"] in ("IN_TRANSIT", "SELESAI"):
            events.append((t["local_timestamp"], t["sku_id"], -t["jumlah"]))
        if t["status_transfer"] == "SELESAI":
            dst = sku_of[(nama_to_pid[t["proyek_tujuan"]], t["nama_barang"])]
            events.append((t["local_timestamp"], dst, t["jumlah"]))
    for ts, sku, delta in sorted(events, key=lambda e: e[0]):
        final[sku] += delta
        if final[sku] < 0:
            raise SystemExit(f"BUG generator: stok negatif pada {sku} — hentikan.")

    # ---- stok_minimum: ~2 barang/proyek dibuat memicu peringatan (stok ≤ 1,5×min) ----
    low_skus = set()
    for pid, names in CATALOG_PLAN.items():
        skus = [sku_of[(pid, n)] for n in names]
        for s in rng.sample(skus, 2):
            low_skus.add(s)
    for k in katalog:
        s = k["sku_id"]
        k["stok_lokal"] = final[s]
        if s in low_skus:
            k["stok_minimum"] = max(1, math.ceil(final[s] / 1.5))   # → stok ≤ 1,5×min (peringatan)
        else:
            k["stok_minimum"] = final[s] // 3                        # aman (stok > 1,5×min)

    dataset = {
        "generated_at": datetime.now(WIB).isoformat(),
        "source_backup": backup_name,
        "proyek_baru": [],
        "mandor": mandor_docs,
        "katalog": katalog,
        "mutasi": mutasi,
        "transfer": transfer,
        "meta": {
            "final_stock": final,
            "low_stock_skus": sorted(low_skus),
            "counts": {"mandor": len(mandor_docs), "katalog": len(katalog),
                       "mutasi": len(mutasi), "transfer": len(transfer)},
        },
    }
    # buang mandor_ref? tetap disimpan (dipakai writer utk resolve uid) — bukan field Firestore.

    with open(DATASET_PATH, "w", encoding="utf-8") as f:
        json.dump(dataset, f, ensure_ascii=False, indent=2)
    with open(ACCOUNTS_PATH, "w", encoding="utf-8") as f:
        json.dump({"generated_at": dataset["generated_at"], "accounts": accounts},
                  f, ensure_ascii=False, indent=2)

    # ---- Ringkasan (tanpa password) ----
    print(f"Sumber backup : {backup_name}")
    print(f"Dataset       : {os.path.relpath(DATASET_PATH, ROOT)}")
    print(f"Akun rahasia  : {os.path.relpath(ACCOUNTS_PATH, ROOT)} (gitignored, password TIDAK dicetak)\n")
    print("JUMLAH:", dataset["meta"]["counts"])
    per_pj = {pid: sum(1 for k in katalog if k["id_proyek"] == pid) for pid in CATALOG_PLAN}
    print("Katalog/proyek:", per_pj)
    warn = sum(1 for k in katalog if k["stok_minimum"] > 0 and k["stok_lokal"] <= k["stok_minimum"] * 1.5)
    print("Barang memicu peringatan stok:", warn)
    st = {s: sum(1 for t in transfer if t["status_transfer"] == s)
          for s in ("IN_TRANSIT", "SELESAI", "DIBATALKAN")}
    print("Status transfer:", st)
    print("Mandor:", [f"{m['username']}->{m['id_proyek']}" for m in mandor_docs])


if __name__ == "__main__":
    main()
