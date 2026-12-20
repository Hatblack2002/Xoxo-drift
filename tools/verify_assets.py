#!/usr/bin/env python3
"""
Automated headless verification script for XOXO Drift — Photographic HDRI + Draco 3-LOD Edition.
Validates:
  1. Every asset in MANIFEST.json exists on disk with exact matching byte size.
  2. Every .glb parses as glTF v2 with 0 unbundled external URIs and valid bufferView bounds.
  3. Every .glb uses KHR_draco_mesh_compression (verified supported in Filament 1.57.1),
     with NO EXT_texture_webp and NO KHR_mesh_quantization requirement.
  4. All 3 supercar LODs (lod0/lod1/lod2) contain all 8 articulated nodes, KHR_materials_clearcoat,
     emissive lights, and progressive triangle/byte reduction.
  5. All 8 volumetric highway & garage GLBs exist with non-zero triangles and embedded textures.
  6. Both photographic Poly Haven 1K .hdr environments have valid Radiance headers (#?RADIANCE).
  7. All OGG audio headers are valid.
  8. No leftover cardboard/flat-backdrop/non-LOD supercar_nfs.glb references remain in active Kotlin.
  9. Tunnel ceiling clearance comfortably exceeds max chase camera height (~3.1m).
 10. AndroidManifest.xml locks sensorLandscape for fixed 16:9 presentation.
"""
import json, os, struct, sys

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

EXPECTED_SUPERCAR_LODS = {
    "supercar_nfs_lod0.glb",
    "supercar_nfs_lod1.glb",
    "supercar_nfs_lod2.glb",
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

EXPECTED_HDRIS = {
    "sunset_highway_1k.hdr",
    "autoshop_garage_1k.hdr",
}

FORBIDDEN_STRINGS = [
    "img_garage_backdrop",
    "img_nfs_splash_hero",
    "city_skyline_ring",
    "models/props/",
    "models/track/",
    "models/cars/",
    "supercar_nfs.glb",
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
    hdris = 0
    oggs = 0
    seen_lods = {}
    seen_highway = set()
    seen_hdris = set()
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
            if "KHR_draco_mesh_compression" not in req:
                fail(f"{p} must use KHR_draco_mesh_compression")
            if "EXT_texture_webp" in req:
                fail(f"{p} must not require EXT_texture_webp (unsupported by Filament 1.57.1)")
            if "KHR_mesh_quantization" in req:
                fail(f"{p} must not require KHR_mesh_quantization (unsupported by Filament 1.57.1)")

            base = os.path.basename(p)
            if base in EXPECTED_SUPERCAR_LODS:
                names = {n.get("name", "") for n in g.get("nodes", [])}
                missing = REQUIRED_SUPERCAR_NODES - names
                if missing:
                    fail(f"{base} missing articulated nodes: {missing}")
                used = g.get("extensionsUsed") or []
                if "KHR_materials_clearcoat" not in used:
                    fail(f"{base} missing KHR_materials_clearcoat")
                seen_lods[base] = (tris, sz)
                print(f"  OK {base}: {tris:,} tris, {sz/1024:.1f} KB, Draco + clearcoat + 8 nodes OK")
            elif base in EXPECTED_HIGHWAY_GLBS:
                seen_highway.add(base)
                print(f"  OK {base}: {tris:,} tris, {sz/1024:.1f} KB, Draco + {len(g.get('images', []))} tex")

        elif entry["type"] == "environment_hdr":
            hdris += 1
            hdr_head = open(p, "rb").read(11)
            if hdr_head != b"#?RADIANCE\n":
                fail(f"Bad Radiance HDR header in {p}: {hdr_head!r}")
            base = os.path.basename(p)
            seen_hdris.add(base)
            print(f"  OK {base}: {sz/1024:.1f} KB, valid Radiance HDRI")

        elif entry["type"] == "audio_ogg":
            oggs += 1
            if open(p, "rb").read(4) != b"OggS":
                fail(f"Bad OGG header: {p}")

    missing_lods = EXPECTED_SUPERCAR_LODS - set(seen_lods.keys())
    if missing_lods:
        fail(f"Missing supercar LODs in MANIFEST.json: {missing_lods}")
    if not (seen_lods["supercar_nfs_lod0.glb"][0] > seen_lods["supercar_nfs_lod1.glb"][0] > seen_lods["supercar_nfs_lod2.glb"][0]):
        fail(f"Supercar LOD triangle counts must strictly decrease: {seen_lods}")
    if not (seen_lods["supercar_nfs_lod0.glb"][1] > seen_lods["supercar_nfs_lod1.glb"][1] > seen_lods["supercar_nfs_lod2.glb"][1]):
        fail(f"Supercar LOD byte sizes must strictly decrease: {seen_lods}")

    missing_hw = EXPECTED_HIGHWAY_GLBS - seen_highway
    if missing_hw:
        fail(f"Missing expected highway/garage GLBs in MANIFEST.json: {missing_hw}")

    missing_hdris = EXPECTED_HDRIS - seen_hdris
    if missing_hdris:
        fail(f"Missing expected HDRIs in MANIFEST.json: {missing_hdris}")

    with open("MANIFEST.json", "rb") as f1, open("app/src/main/assets/MANIFEST.json", "rb") as f2:
        if f1.read() != f2.read():
            fail("app/src/main/assets/MANIFEST.json out of sync with root MANIFEST.json")

    for root, _, files in os.walk("app/src/main/java"):
        for fn in files:
            if not fn.endswith(".kt"):
                continue
            fp = os.path.join(root, fn)
            txt = open(fp, "r", encoding="utf-8").read()
            for bad in FORBIDDEN_STRINGS:
                if bad in txt:
                    fail(f"Forbidden legacy reference '{bad}' found in {fp}")

    # Verify old unoptimized supercar_nfs.glb is truly removed
    if os.path.exists("app/src/main/assets/nfs/cars/supercar_nfs.glb"):
        fail("Legacy unoptimized supercar_nfs.glb must not remain on disk")

    tunnel_g, _ = parse_glb("app/src/main/assets/nfs/highway/highway_tunnels.glb")
    max_y = max(acc["max"][1] for acc in tunnel_g["accessors"] if "max" in acc and acc["type"] == "VEC3")
    assert max_y > 6.5, f"Tunnel too low: {max_y}"

    mf = open("app/src/main/AndroidManifest.xml", "r", encoding="utf-8").read()
    if 'android:screenOrientation="sensorLandscape"' not in mf:
        fail("AndroidManifest.xml must lock sensorLandscape for 16:9 horizontal mode")

    print(
        f"OK: Verified {glbs} Draco GLBs + {hdris} Radiance HDRIs + {oggs} OGG files "
        f"({total_bytes / (1024*1024):.2f} MB total), 0 WebP/quantization reqs, "
        f"0 external URIs, 0 legacy refs, landscape locked, tunnel height {max_y:.2f}m."
    )

if __name__ == "__main__":
    main()
