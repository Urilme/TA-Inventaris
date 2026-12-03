#!/usr/bin/env python3
"""
Inventaris Firestore (READ-ONLY) + backup penuh — Tahap 1 seeding dummy skripsi.

TIDAK menulis / menghapus apa pun ke Firestore. Hanya:
  1. Sign-in admin lewat Identity Toolkit (kredensial dari env FIREBASE_EMAIL / FIREBASE_PASSWORD).
  2. Membaca seluruh dokumen koleksi: users, proyek, katalog, mutasi, transfer.
  3. Menyimpan salinan mentah (decoded) ke backup/firestore_backup_<tanggal>.json.
  4. Mencetak ringkasan: daftar proyek, daftar user + proyeknya, jumlah dokumen per koleksi.

Pakai:
  FIREBASE_EMAIL=... FIREBASE_PASSWORD=... python scripts/inventory_firestore.py

Kredensial TIDAK pernah ditulis ke file. project_id & API key dibaca dari google-services.json.
"""
import json
import os
import sys
import urllib.request
import urllib.error
from datetime import date

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
COLLECTIONS = ["users", "proyek", "katalog", "mutasi", "transfer"]


def load_config():
    with open(os.path.join(ROOT, "google-services.json"), encoding="utf-8") as f:
        gs = json.load(f)
    return gs["project_info"]["project_id"], gs["client"][0]["api_key"][0]["current_key"]


def creds():
    email = os.environ.get("FIREBASE_EMAIL")
    password = os.environ.get("FIREBASE_PASSWORD")
    if not email or not password:
        sys.exit("ERROR: set env FIREBASE_EMAIL dan FIREBASE_PASSWORD dulu (kredensial admin).")
    return email, password


def _req(method, url, payload=None, headers=None):
    data = json.dumps(payload).encode() if payload is not None else None
    r = urllib.request.Request(url, data=data, method=method)
    r.add_header("Content-Type", "application/json")
    for k, v in (headers or {}).items():
        r.add_header(k, v)
    with urllib.request.urlopen(r) as resp:
        body = resp.read().decode()
        return json.loads(body) if body else {}


def sign_in(api_key, email, password):
    res = _req(
        "POST",
        f"https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key={api_key}",
        {"email": email, "password": password, "returnSecureToken": True},
    )
    return res["idToken"], res["localId"]


def decode_value(v):
    """Firestore REST Value -> Python biasa (subset tipe yang dipakai app)."""
    if "stringValue" in v:
        return v["stringValue"]
    if "integerValue" in v:
        return int(v["integerValue"])
    if "doubleValue" in v:
        return v["doubleValue"]
    if "booleanValue" in v:
        return v["booleanValue"]
    if "timestampValue" in v:
        return v["timestampValue"]
    if "nullValue" in v:
        return None
    if "mapValue" in v:
        return {k: decode_value(x) for k, x in v["mapValue"].get("fields", {}).items()}
    if "arrayValue" in v:
        return [decode_value(x) for x in v["arrayValue"].get("values", [])]
    return v  # tipe tak dikenal — biarkan mentah


def read_collection(base, coll, hdr):
    docs = []
    page_token = None
    while True:
        url = f"{base}/{coll}?pageSize=300"
        if page_token:
            url += f"&pageToken={page_token}"
        try:
            res = _req("GET", url, headers=hdr)
        except urllib.error.HTTPError as e:
            print(f"  ! gagal baca {coll}: HTTP {e.code} {e.read().decode()[:200]}")
            return docs
        for doc in res.get("documents", []):
            doc_id = doc["name"].split("/documents/")[-1].split("/", 1)[-1]
            fields = {k: decode_value(v) for k, v in doc.get("fields", {}).items()}
            docs.append({"id": doc_id, "fields": fields})
        page_token = res.get("nextPageToken")
        if not page_token:
            break
    return docs


def main():
    project, api_key = load_config()
    email, password = creds()
    token, uid = sign_in(api_key, email, password)
    hdr = {"Authorization": f"Bearer {token}"}
    base = f"https://firestore.googleapis.com/v1/projects/{project}/databases/(default)/documents"
    print(f"Login OK (uid={uid}) | project={project}\n")

    backup = {}
    for c in COLLECTIONS:
        backup[c] = read_collection(base, c, hdr)

    # Verifikasi peran akun yang login (butuh admin untuk baca/tulis lintas proyek).
    me = next((u for u in backup["users"] if u["id"] == uid), None)
    my_role = me["fields"].get("role") if me else "(dokumen users/{uid} tidak ada)"
    print(f"Peran akun login: role={my_role}\n")

    # Simpan backup mentah
    backup_dir = os.path.join(ROOT, "backup")
    os.makedirs(backup_dir, exist_ok=True)
    out = os.path.join(backup_dir, f"firestore_backup_{date.today().isoformat()}.json")
    with open(out, "w", encoding="utf-8") as f:
        json.dump(backup, f, ensure_ascii=False, indent=2)
    print(f"Backup tersimpan: {os.path.relpath(out, ROOT)}\n")

    # ---- Ringkasan ----
    print("== JUMLAH DOKUMEN PER KOLEKSI ==")
    for c in COLLECTIONS:
        print(f"  {c:9s}: {len(backup[c])}")
    print()

    print("== PROYEK (registry) ==")
    for p in sorted(backup["proyek"], key=lambda d: d["id"]):
        f = p["fields"]
        print(f"  {f.get('id_proyek', p['id']):15s} | {f.get('nama_proyek', '')}")
    print()

    print("== USERS ==")
    for u in sorted(backup["users"], key=lambda d: (d["fields"].get("role", ''), d["fields"].get("nama", ''))):
        f = u["fields"]
        uname = f.get("username", f.get("email", "-"))
        print(f"  [{f.get('role','?'):6s}] {f.get('nama','?'):22s} | user={uname:18s} "
              f"| {f.get('id_proyek','-')} / {f.get('nama_proyek','-')}")
    print()

    # Sebaran katalog & mutasi per proyek (untuk perencanaan dataset)
    def by_proyek(coll):
        agg = {}
        for d in backup[coll]:
            pid = d["fields"].get("id_proyek", "(kosong)")
            agg[pid] = agg.get(pid, 0) + 1
        return agg

    print("== KATALOG per id_proyek ==", by_proyek("katalog"))
    print("== MUTASI  per id_proyek ==", by_proyek("mutasi"))
    print("== TRANSFER status ==", {
        s: sum(1 for d in backup["transfer"] if d["fields"].get("status_transfer") == s)
        for s in ("IN_TRANSIT", "SELESAI", "DIBATALKAN")
    })


if __name__ == "__main__":
    main()
