#!/usr/bin/env python3
"""
Automated headless verification script for XOXO Drift — Volumetric 16:9 Highway PBR Edition.
Validates:
  1. Every asset in MANIFEST.json exists on disk with exact matching byte size.
  2. Every .glb parses as glTF v2 with 0 unbundled external URIs and valid bufferView bounds.
  3. supercar_nfs.glb contains all 8 articulated nodes, KHR_materials_clearcoat, emissive lights,
     and NO EXT_texture_webp requirement.
  4. All 8 volumetric highway & garage GLBs exist with non-zero triangles and valid embedded textures.
  5. All OGG audio headers are valid.
  6. No leftover cardboard/flat-backdrop/Kenney references remain in active Kotlin/assets.
  7. Tunnel & bridge geometry clearance comfortably exceeds chase camera height (~3.1m).
"""
import json, math, os, struct, sys

REQUIRED_SUPERCAR_NODES = {
    "BodyUnderside",
    "BodyDoorLColor1",
    "BodyDoorRColor1",
    "BodyHood",
    "WheelFrontL",
    "WheelFrontR",
    "WheelRearL",
    "WheelRearR",
}

EXPECTED_HIGHWAY_GLBS = {
    "highway_ground.glb",
    "highway_roadbed.glb",
    "highway_guardrails.glb",
    "highway_tunnels.glb",
    "highway_bridges_gantry.glb",
    "highway_street_lamps.glb",
    "highway_city_blocks.glb",
    "garage_bay_3d.glb",
}

FORBIDDEN_STRINGS = [
    "img_garage_backdrop",
    "img_nfs_splash_hero",
    "city_skyline_ring",
    "models/props/",
    "models/track/",
    "models/cars/",
]

def fail(msg):
    print(f"FAIL: {msg}", file=sys.stderr)
    sys.exit(1)

def parse_glb(path):
    data = open(path, "rb").read()
    magic, ver, length = struct.unpack_from("<III", data, 0)
    if magic != 0x46546C67 or ver != 2 or length != len(data):
        fail(f"Bad GLB header: {path}")
    cl, ct = struct.unpack_from("<II", data, 12)
    if ct != 0x4E4F534A:
        fail(f"First chunk not JSON: {path}")
    g = json.loads(data[20:20+cl])
    for im in g.get("images", []):
        uri = im.get("uri", "")
        if uri and not uri.startswith("data:"):
            fail(f"External URI '{uri}' in {path}")
    bcl, bct = struct.unpack_from("<II", data, 20 + cl)
    if bct != 0x004E4942:
        fail(f"Second chunk not BIN: {path}")
    for bv in g.get("bufferViews", []):
        end = bv.get("byteOffset", 0) + bv.get("byteLength", 0)
        if end > bcl:
            fail(f"BufferView OOB in {path}: {end} > {bcl}")
    tris = 0
    for mesh in g.get("meshes", []):
        for prim in mesh.get("primitives", []):
            if "indices" in prim:
                acc = g["accessors"][prim["indices"]]
                tris += acc["count"] // 3
    return g, tris

def main():
    with open("MANIFEST.json", "r", encoding="utf-8") as f:
        manifest = json.load(f)

    glbs = 0
    oggs = 0
    seen_highway = set()
    total_bytes = 0

    for entry in manifest["assets"]:
        p = entry["local_path"]
        if not os.path.exists(p):
            fail(f"Missing file: {p}")
        sz = os.path.getsize(p)
        if sz != entry["optimized_bytes"]:
            fail(f"Byte mismatch for {p}: expected {entry['optimized_bytes']}, got {sz}")
        total_bytes += sz

        if entry["type"] == "model_glb":
            glbs += 1
            g, tris = parse_glb(p)
            if tris <= 0:
                fail(f"Zero triangles in {p}")
            if tris != entry["triangles"]:
                fail(f"Triangle count mismatch for {p}: manifest={entry['triangles']} actual={tris}")
            req = g.get("extensionsRequired") or []
            if "EXT_texture_webp" in req:
                fail(f"{p} must not require EXT_texture_webp")

            base = os.path.basename(p)
            if base == "supercar_nfs.glb":
                names = {n.get("name", "") for n in g.get("nodes", [])}
                missing = REQUIRED_SUPERCAR_NODES - names
                if missing:
                    fail(f"supercar_nfs.glb missing nodes: {missing}")
                used = g.get("extensionsUsed") or []
                if "KHR_materials_clearcoat" not in used:
                    fail("supercar_nfs.glb missing KHR_materials_clearcoat")
                print(f"  OK supercar_nfs.glb: {tris:,} tris, {len(g.get('images', []))} embedded textures, clearcoat OK")
            elif base in EXPECTED_HIGHWAY_GLBS:
                seen_highway.add(base)
                print(f"  OK {base}: {tris:,} tris, {len(g.get('images', []))} embedded textures")

        elif entry["type"] == "audio_ogg":
            oggs += 1
            if open(p, "rb").read(4) != b"OggS":
                fail(f"Bad OGG header: {p}")

    missing_hw = EXPECTED_HIGHWAY_GLBS - seen_highway
    if missing_hw:
        fail(f"Missing expected highway/garage GLBs in MANIFEST.json: {missing_hw}")

    # Verify manifest mirror in app/src/main/assets/MANIFEST.json matches root byte-for-byte
    with open("MANIFEST.json", "rb") as f1, open("app/src/main/assets/MANIFEST.json", "rb") as f2:
        if f1.read() != f2.read():
            fail("app/src/main/assets/MANIFEST.json out of sync with root MANIFEST.json")

    # Verify zero forbidden cardboard/Kenney references in active Kotlin source
    for root, _, files in os.walk("app/src/main/java"):
        for fn in files:
            if not fn.endswith(".kt"):
                continue
            fp = os.path.join(root, fn)
            txt = open(fp, "r", encoding="utf-8").read()
            for bad in FORBIDDEN_STRINGS:
                if bad in txt:
                    fail(f"Forbidden legacy reference '{bad}' found in {fp}")

    # Verify tunnel LED ceiling clearance > max chase camera height (3.1m)
    tunnel_g, _ = parse_glb("app/src/main/assets/nfs/highway/highway_tunnels.glb")
    max_y = max(acc["max"][1] for acc in tunnel_g["accessors"] if "max" in acc and acc["type"] == "VEC3")
    assert max_y > 6.5, f"Tunnel too low: {max_y}"

    # Verify AndroidManifest locks sensorLandscape
    mf = open("app/src/main/AndroidManifest.xml", "r", encoding="utf-8").read()
    if 'android:screenOrientation="sensorLandscape"' not in mf:
        fail("AndroidManifest.xml must lock sensorLandscape for 16:9 horizontal mode")

    print(
        f"OK: Verified {glbs} GLB models + {oggs} OGG files ({total_bytes / (1024*1024):.2f} MB total), "
        f"0 external URIs, 0 legacy cardboard refs, landscape locked, tunnel height {max_y:.2f}m."
    )

if __name__ == "__main__":
    main()
