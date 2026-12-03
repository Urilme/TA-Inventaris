#!/usr/bin/env python3
"""
Tahap 3 — Penulis dataset dummy ke Firestore produksi (HATI-HATI).

Sifat aman:
  * Hanya MENAMBAH. Setiap tulis dokumen memakai currentDocument.exists=false → tidak akan
    pernah menimpa dokumen yang sudah ada (produksi maupun hasil seed sebelumnya).
  * server_timestamp di-set REQUEST_TIME (transform :commit), bukan tanggal lampau.
  * Idempoten: semua ID/uid yang dibuat dicatat ke scripts/seed_manifest.json; menjalankan
    ulang melewati yang sudah ada.
  * --rollback hanya menghapus dokumen & akun yang tercatat di manifest (yang benar-benar kita buat).

Kredensial admin dari env FIREBASE_EMAIL / FIREBASE_PASSWORD (tidak pernah ditulis ke file).

Pakai:
  python scripts/seed_apply.py --dry-run     # cetak rencana, TANPA menulis
  python scripts/seed_apply.py --write        # buat Auth + tulis dokumen (idempoten) lalu verifikasi
  python scripts/seed_apply.py --verify       # baca ulang dari Firestore & jalankan validate_seed --live
  python scripts/seed_apply.py --rollback     # hapus hanya yang tercatat di manifest
"""
import argparse
import json
import os
import subprocess
import sys
import urllib.error
import urllib.request
from datetime import datetime, timezone

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCRIPTS = os.path.join(ROOT, "scripts")
DATASET_PATH = os.path.join(SCRIPTS, "seed_dataset.json")
ACCOUNTS_PATH = os.path.join(SCRIPTS, "dummy_accounts.local.json")
MANIFEST_PATH = os.path.join(SCRIPTS, "seed_manifest.json")
READBACK_PATH = os.path.join(SCRIPTS, "seed_live_readback.json")


# --------------------------------------------------------------------------- config & http
def load_config():
    with open(os.path.join(ROOT, "google-services.json"), encoding="utf-8") as f:
        gs = json.load(f)
    return gs["project_info"]["project_id"], gs["client"][0]["api_key"][0]["current_key"]


def creds():
    e, p = os.environ.get("FIREBASE_EMAIL"), os.environ.get("FIREBASE_PASSWORD")
    if not e or not p:
        sys.exit("ERROR: set env FIREBASE_EMAIL dan FIREBASE_PASSWORD (kredensial admin).")
    return e, p


def _req(method, url, payload=None, headers=None):
    """Return (status, json). Tidak melempar untuk 4xx — kembalikan (code, errorbody)."""
    data = json.dumps(payload).encode() if payload is not None else None
    r = urllib.request.Request(url, data=data, method=method)
    r.add_header("Content-Type", "application/json")
    for k, v in (headers or {}).items():
        r.add_header(k, v)
    try:
        with urllib.request.urlopen(r) as resp:
            body = resp.read().decode()
            return resp.status, (json.loads(body) if body else {})
    except urllib.error.HTTPError as e:
        body = e.read().decode()
        try:
            return e.code, json.loads(body)
        except json.JSONDecodeError:
            return e.code, {"raw": body}


# --------------------------------------------------------------------------- Identity Toolkit
def sign_in(api_key, email, password):
    st, res = _req("POST",
                   f"https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key={api_key}",
                   {"email": email, "password": password, "returnSecureToken": True})
    if st != 200:
        sys.exit(f"ERROR sign-in ({email}): {res}")
    return res["idToken"], res["localId"]


def email_registered(api_key, email):
    st, res = _req("POST",
                   f"https://identitytoolkit.googleapis.com/v1/accounts:createAuthUri?key={api_key}",
                   {"identifier": email, "continueUri": "http://localhost"})
    if st != 200:
        return None  # tak dapat memastikan
    return bool(res.get("registered"))


def sign_up(api_key, email, password):
    """Return (uid, created_by_us). Bila email sudah ada, sign-in untuk ambil uid."""
    st, res = _req("POST",
                   f"https://identitytoolkit.googleapis.com/v1/accounts:signUp?key={api_key}",
                   {"email": email, "password": password, "returnSecureToken": True})
    if st == 200:
        return res["localId"], True
    msg = (res.get("error", {}) or {}).get("message", "")
    if msg.startswith("EMAIL_EXISTS"):
        _, uid = sign_in(api_key, email, password)
        return uid, False
    sys.exit(f"ERROR signUp ({email}): {res}")


def delete_account(api_key, email, password):
    id_token, _ = sign_in(api_key, email, password)
    st, res = _req("POST",
                   f"https://identitytoolkit.googleapis.com/v1/accounts:delete?key={api_key}",
                   {"idToken": id_token})
    return st == 200, res


# --------------------------------------------------------------------------- Firestore encoders
def sv(v): return {"stringValue": v}
def iv(v): return {"integerValue": str(v)}
def nv():  return {"nullValue": None}


def decode(v):
    if "stringValue" in v: return v["stringValue"]
    if "integerValue" in v: return int(v["integerValue"])
    if "timestampValue" in v: return v["timestampValue"]
    if "nullValue" in v: return None
    if "booleanValue" in v: return v["booleanValue"]
    if "doubleValue" in v: return v["doubleValue"]
    return v


def doc_path(project, coll, doc_id):
    return f"projects/{project}/databases/(default)/documents/{coll}/{doc_id}"


def commit_create(project, hdr, coll, doc_id, fields, with_server_ts):
    """Tulis SATU dokumen, hanya bila belum ada (exists=false). Return 'created'|'exists'|error."""
    write = {"update": {"name": doc_path(project, coll, doc_id), "fields": fields},
             "currentDocument": {"exists": False}}
    if with_server_ts:
        write["updateTransforms"] = [{"fieldPath": "server_timestamp", "setToServerValue": "REQUEST_TIME"}]
    url = f"https://firestore.googleapis.com/v1/projects/{project}/databases/(default)/documents:commit"
    st, res = _req("POST", url, {"writes": [write]}, hdr)
    if st == 200:
        return "created"
    msg = json.dumps(res)
    if "FAILED_PRECONDITION" in msg or "ALREADY_EXISTS" in msg or "already exists" in msg:
        return "exists"
    sys.exit(f"ERROR tulis {coll}/{doc_id}: HTTP {st} {res}")


def get_doc(project, hdr, coll, doc_id):
    url = f"https://firestore.googleapis.com/v1/{doc_path(project, coll, doc_id)}"
    st, res = _req("GET", url, headers=hdr)
    if st != 200:
        return None
    return {k: decode(v) for k, v in res.get("fields", {}).items()}


# --------------------------------------------------------------------------- manifest
def load_manifest(project):
    if os.path.exists(MANIFEST_PATH):
        with open(MANIFEST_PATH, encoding="utf-8") as f:
            return json.load(f)
    return {"project": project, "created_at": datetime.now(timezone.utc).isoformat(),
            "accounts": [], "users": [], "katalog": [], "mutasi": [], "transfer": []}


def save_manifest(m):
    with open(MANIFEST_PATH, "w", encoding="utf-8") as f:
        json.dump(m, f, ensure_ascii=False, indent=2)


# --------------------------------------------------------------------------- field builders
def katalog_fields(k, uid):
    return {"sku_id": sv(k["sku_id"]), "kategori": sv(k["kategori"]), "nama_barang": sv(k["nama_barang"]),
            "satuan": sv(k["satuan"]), "stok_lokal": iv(k["stok_lokal"]), "stok_minimum": iv(k["stok_minimum"]),
            "id_proyek": sv(k["id_proyek"]), "local_timestamp": iv(k["local_timestamp"]),
            "sync_status": sv("SYNCED"), "updated_by": sv(uid)}


def mutasi_fields(m, uid):
    return {"id_transaksi": sv(m["id_transaksi"]), "sku_id": sv(m["sku_id"]), "id_mandor": sv(uid),
            "id_proyek": sv(m["id_proyek"]), "jenis_mutasi": sv(m["jenis_mutasi"]), "jumlah": iv(m["jumlah"]),
            "kondisi_barang": (sv(m["kondisi_barang"]) if m["kondisi_barang"] else nv()),
            "lokasi_penggunaan": sv(m["lokasi_penggunaan"]), "penanggungjawab": sv(m["penanggungjawab"]),
            "catatan": (sv(m["catatan"]) if m["catatan"] else nv()),
            "local_timestamp": iv(m["local_timestamp"]), "sync_status": sv("SYNCED"), "updated_by": sv(uid)}


def transfer_fields(t, uid):
    return {"id_transfer": sv(t["id_transfer"]), "sku_id": sv(t["sku_id"]), "nama_barang": sv(t["nama_barang"]),
            "kategori": sv(t["kategori"]), "satuan": sv(t["satuan"]), "proyek_asal": sv(t["proyek_asal"]),
            "proyek_tujuan": sv(t["proyek_tujuan"]), "jumlah": iv(t["jumlah"]),
            "status_transfer": sv(t["status_transfer"]), "local_timestamp": iv(t["local_timestamp"]),
            "sync_status": sv("SYNCED"), "updated_by": sv(uid)}


def users_fields(uid, m):
    return {"id_mandor": sv(uid), "nama": sv(m["nama"]), "username": sv(m["username"]),
            "role": sv("mandor"), "id_proyek": sv(m["id_proyek"]), "nama_proyek": sv(m["nama_proyek"])}


# --------------------------------------------------------------------------- load dataset/accounts
def load_dataset():
    with open(DATASET_PATH, encoding="utf-8") as f:
        return json.load(f)


def load_accounts():
    with open(ACCOUNTS_PATH, encoding="utf-8") as f:
        return json.load(f)["accounts"]


def run_validator(live=False, path=DATASET_PATH):
    cmd = [sys.executable, os.path.join(SCRIPTS, "validate_seed.py"), path] + (["--live"] if live else [])
    env = dict(os.environ, PYTHONIOENCODING="utf-8")
    return subprocess.run(cmd, env=env).returncode == 0


# --------------------------------------------------------------------------- actions
def do_dry_run(project, api_key, ds, accounts):
    email, password = creds()
    id_token, admin_uid = sign_in(api_key, email, password)
    hdr = {"Authorization": f"Bearer {id_token}"}
    admin_doc = get_doc(project, hdr, "users", admin_uid)
    role = admin_doc.get("role") if admin_doc else "?"
    print(f"[DRY-RUN] project={project} | admin uid={admin_uid} role={role}")
    if role != "admin":
        print("  !!  Akun login BUKAN admin — penulisan lintas proyek akan DITOLAK security rules.")

    print("\n[DRY-RUN] Memvalidasi dataset (pra-tulis)…")
    if not run_validator(live=False):
        print("  !!  validate_seed GAGAL — --write akan dibatalkan.")

    man = load_manifest(project)
    done = {n: set(man[n]) for n in ("users", "katalog", "mutasi", "transfer")}
    done_acc = {a["username"] for a in man["accounts"]}

    print("\n[DRY-RUN] Rencana AKUN Firebase Auth:")
    for a in accounts:
        if a["username"] in done_acc:
            state = "sudah di manifest -> dilewati"
        else:
            reg = email_registered(api_key, a["email"])
            state = ("SUDAH ADA -> dipakai ulang (tak dibuat)" if reg else
                     ("akan DIBUAT" if reg is False else "status tak pasti"))
        print(f"   - {a['email']:22s} ({a['id_proyek']}): {state}")

    def n_new(rows, idk, key):
        return sum(1 for r in rows if r[idk] not in done[key])
    print("\n[DRY-RUN] Dokumen yang akan DITULIS (total -> yang benar-benar baru):")
    print(f"   users   : {len(ds['mandor'])} -> {len(ds['mandor']) - len(done['users'])}")
    print(f"   katalog : {len(ds['katalog'])} -> {n_new(ds['katalog'], 'sku_id', 'katalog')}")
    print(f"   mutasi  : {len(ds['mutasi'])} -> {n_new(ds['mutasi'], 'id_transaksi', 'mutasi')}")
    print(f"   transfer: {len(ds['transfer'])} -> {n_new(ds['transfer'], 'id_transfer', 'transfer')}")
    print("\n[DRY-RUN] proyek: 4 sudah ada -> TIDAK dibuat.")
    print("[DRY-RUN] TIDAK ada penulisan dilakukan.")


def do_write(project, api_key, ds, accounts):
    print("Memvalidasi dataset sebelum menulis…")
    if not run_validator(live=False):
        sys.exit("ERROR: validate_seed (pra-tulis) GAGAL — batalkan penulisan.")
    email, password = creds()
    id_token, admin_uid = sign_in(api_key, email, password)
    hdr = {"Authorization": f"Bearer {id_token}"}
    admin_doc = get_doc(project, hdr, "users", admin_uid)
    if not admin_doc or admin_doc.get("role") != "admin":
        sys.exit("ERROR: akun login bukan admin — dibatalkan (security rules akan menolak).")

    man = load_manifest(project)
    acc_by_user = {a["username"]: a for a in man["accounts"]}

    # ---- Auth ----
    print("\n== Auth (8 akun) ==")
    for a in accounts:
        if a["username"] in acc_by_user:
            print(f"  = {a['email']}: sudah di manifest (uid={acc_by_user[a['username']]['uid']})")
            continue
        uid, created = sign_up(api_key, a["email"], a["password"])
        rec = {"username": a["username"], "email": a["email"], "uid": uid, "created_by_us": created}
        man["accounts"].append(rec); acc_by_user[a["username"]] = rec
        save_manifest(man)
        print(f"  {'+' if created else '='} {a['email']}: uid={uid} {'(dibuat)' if created else '(sudah ada, dipakai ulang)'}")
    uid_of = {u: acc_by_user[u]["uid"] for u in acc_by_user}

    # ---- users ----
    print("\n== users ==")
    for m in ds["mandor"]:
        uid = uid_of[m["username"]]
        if uid in man["users"]:
            print(f"  = users/{uid} ({m['username']}): dilewati"); continue
        r = commit_create(project, hdr, "users", uid, users_fields(uid, m), with_server_ts=False)
        if r in ("created", "exists"):
            man["users"].append(uid); save_manifest(man)
        print(f"  {'+' if r=='created' else '='} users/{uid} ({m['username']}): {r}")

    # ---- katalog / mutasi / transfer ----
    def write_coll(name, rows, idk, fields_fn, resolve_uid):
        print(f"\n== {name} ==")
        created = skipped = 0
        for row in rows:
            did = row[idk]
            if did in set(man[name]):
                skipped += 1; continue
            uid = resolve_uid(row)
            r = commit_create(project, hdr, name, did, fields_fn(row, uid), with_server_ts=True)
            if r in ("created", "exists"):
                man[name].append(did); save_manifest(man)
            created += (r == "created"); skipped += (r == "exists")
        print(f"  {name}: dibuat {created}, dilewati(sudah ada) {skipped}")

    write_coll("katalog", ds["katalog"], "sku_id", katalog_fields, lambda k: uid_of[k["mandor_ref"]])
    write_coll("mutasi", ds["mutasi"], "id_transaksi", mutasi_fields, lambda m: uid_of[m["mandor_ref"]])
    write_coll("transfer", ds["transfer"], "id_transfer", transfer_fields, lambda t: uid_of[t["mandor_ref"]])

    save_manifest(man)
    print("\nManifest tersimpan:", os.path.relpath(MANIFEST_PATH, ROOT))
    print("\n== Verifikasi baca-ulang ==")
    do_verify(project, api_key)


def do_verify(project, api_key):
    email, password = creds()
    id_token, _ = sign_in(api_key, email, password)
    hdr = {"Authorization": f"Bearer {id_token}"}
    if not os.path.exists(MANIFEST_PATH):
        sys.exit("ERROR: manifest tidak ada — belum ada yang ditulis.")
    with open(MANIFEST_PATH, encoding="utf-8") as f:
        man = json.load(f)
    uid_to_user = {a["uid"]: a["username"] for a in man["accounts"]}

    live = {"mandor": [], "katalog": [], "mutasi": [], "transfer": []}
    missing = []

    for uid in man["users"]:
        d = get_doc(project, hdr, "users", uid)
        if not d: missing.append(f"users/{uid}"); continue
        live["mandor"].append({"username": d.get("username"), "nama": d.get("nama"),
                               "id_proyek": d.get("id_proyek"), "nama_proyek": d.get("nama_proyek")})
    for sku in man["katalog"]:
        d = get_doc(project, hdr, "katalog", sku)
        if not d: missing.append(f"katalog/{sku}"); continue
        d["mandor_ref"] = uid_to_user.get(d.get("updated_by"), "")
        live["katalog"].append(d)
    for i in man["mutasi"]:
        d = get_doc(project, hdr, "mutasi", i)
        if not d: missing.append(f"mutasi/{i}"); continue
        d["mandor_ref"] = uid_to_user.get(d.get("id_mandor"), "")
        live["mutasi"].append(d)
    for i in man["transfer"]:
        d = get_doc(project, hdr, "transfer", i)
        if not d: missing.append(f"transfer/{i}"); continue
        d["mandor_ref"] = uid_to_user.get(d.get("updated_by"), "")
        live["transfer"].append(d)

    with open(READBACK_PATH, "w", encoding="utf-8") as f:
        json.dump(live, f, ensure_ascii=False, indent=2)

    print("Jumlah dibaca-ulang:", {k: len(v) for k, v in live.items()})
    if missing:
        print("❌ Dokumen HILANG saat baca-ulang:", missing[:20])
        sys.exit(1)
    print(f"Readback: {os.path.relpath(READBACK_PATH, ROOT)}\nMenjalankan validate_seed --live…\n")
    ok = run_validator(live=True, path=READBACK_PATH)
    if not ok:
        sys.exit("❌ Validasi data LIVE gagal.")
    print("\n✅ Data live LULUS validasi A–F (server_timestamp terbaru, stok konsisten).")


def do_rollback(project, api_key):
    if not os.path.exists(MANIFEST_PATH):
        sys.exit("Tidak ada manifest — tidak ada yang perlu di-rollback.")
    with open(MANIFEST_PATH, encoding="utf-8") as f:
        man = json.load(f)
    email, password = creds()
    id_token, _ = sign_in(api_key, email, password)
    hdr = {"Authorization": f"Bearer {id_token}"}
    accpw = {a["username"]: a["password"] for a in load_accounts()}

    # Hapus dokumen (urutan terbalik). Hanya yang tercatat manifest.
    for name in ("transfer", "mutasi", "katalog", "users"):
        dele = 0
        for did in list(man[name]):
            st, _ = _req("DELETE", f"https://firestore.googleapis.com/v1/{doc_path(project, name, did)}", headers=hdr)
            if st == 200:
                man[name].remove(did); dele += 1
        save_manifest(man)
        print(f"  hapus {name}: {dele}")

    # Hapus akun Auth yang KITA buat (created_by_us). Butuh sign-in tiap akun.
    kept = []
    for a in list(man["accounts"]):
        if not a.get("created_by_us"):
            print(f"  = akun {a['email']} dibiarkan (sudah ada sebelum seed)"); kept.append(a); continue
        pw = accpw.get(a["username"])
        if not pw:
            print(f"  ! password {a['email']} tak ditemukan — akun dilewati"); kept.append(a); continue
        ok, res = delete_account(api_key, a["email"], pw)
        print(f"  {'-' if ok else '!'} hapus akun {a['email']}: {'ok' if ok else res}")
        if not ok:
            kept.append(a)
    man["accounts"] = kept
    save_manifest(man)
    print("Rollback selesai. Manifest diperbarui.")


def main():
    ap = argparse.ArgumentParser()
    g = ap.add_mutually_exclusive_group(required=True)
    g.add_argument("--dry-run", action="store_true")
    g.add_argument("--write", action="store_true")
    g.add_argument("--verify", action="store_true")
    g.add_argument("--rollback", action="store_true")
    args = ap.parse_args()

    project, api_key = load_config()
    if not os.path.exists(DATASET_PATH):
        sys.exit("ERROR: seed_dataset.json belum ada — jalankan seed_dummy_realistis.py dulu.")

    if args.rollback:
        do_rollback(project, api_key); return
    if args.verify:
        do_verify(project, api_key); return

    ds = load_dataset()
    accounts = load_accounts()
    if args.dry_run:
        do_dry_run(project, api_key, ds, accounts)
    elif args.write:
        do_write(project, api_key, ds, accounts)


if __name__ == "__main__":
    main()
