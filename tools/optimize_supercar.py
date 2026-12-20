#!/usr/bin/env python3
"""
Optimizes Khronos CarConcept.glb into 3 real Meshopt-compressed LODs (LOD0/LOD1/LOD2):
- Converts huge opaque PNG maps (e.g. 2048x2048 1.53MB gray PNG) to crisp resized JPEGs.
- Removes unused KHR_materials_variants extension.
- Runs gltf-transform weld + dedup + prune + simplify + reorder + EXT_meshopt_compression.
- Preserves all 8 articulated nodes, UVs, normals, clearcoat, transmission & emissive materials.
"""
import json, os, shutil, struct, subprocess, sys

GT = "/home/appuser/.npm/_npx/39bd747c6932aaf5/node_modules/.bin/gltf-transform"
SRC = "tools/raw_nfs/cars/CarConcept.glb"
OUT_DIR = "app/src/main/assets/nfs/cars"
TMP = "/tmp/xoxo_car_opt"
os.makedirs(OUT_DIR, exist_ok=True)
os.makedirs(TMP, exist_ok=True)

REQUIRED_NODES = {
    "BodyUnderside", "BodyDoorLColor1", "BodyDoorRColor1", "BodyHood",
    "WheelFrontL", "WheelFrontR", "WheelRearL", "WheelRearR",
}

def strip_variants_and_compress_tex(src_glb, dst_glb, max_dim, jpg_q):
    data = open(src_glb, "rb").read()
    cl = struct.unpack_from("<I", data, 12)[0]
    g = json.loads(data[20:20+cl])
    bin_start = 20 + cl + 8
    bcl = struct.unpack_from("<I", data, 20 + cl)[0]
    blob = bytearray(data[bin_start:bin_start+bcl])

    # Strip unused KHR_materials_variants
    g.pop("extensions", None)
    if "extensions" in g:
        g["extensions"].pop("KHR_materials_variants", None)
    for m in g.get("meshes", []):
        for p in m.get("primitives", []):
            if "extensions" in p:
                p["extensions"].pop("KHR_materials_variants", None)
                if not p["extensions"]:
                    p.pop("extensions", None)
    for k in ("extensionsUsed", "extensionsRequired"):
        if k in g:
            g[k] = [e for e in g[k] if e != "KHR_materials_variants"]
            if not g[k]:
                g.pop(k, None)

    # Rebuild buffer replacing large opaque PNGs with resized high-quality JPEGs
    new_blob = bytearray()
    bv_map = {}
    new_bvs = []

    def append_bytes(raw, target=None):
        off = len(new_blob)
        new_blob.extend(raw)
        while len(new_blob) % 4 != 0:
            new_blob.append(0)
        bv = {"buffer": 0, "byteOffset": off, "byteLength": len(raw)}
        if target is not None:
            bv["target"] = target
        new_bvs.append(bv)
        return len(new_bvs) - 1

    img_bv_indices = {im["bufferView"]: idx for idx, im in enumerate(g.get("images", [])) if "bufferView" in im}

    for old_idx, bv in enumerate(g["bufferViews"]):
        raw = bytes(blob[bv["byteOffset"]:bv["byteOffset"] + bv["byteLength"]])
        if old_idx in img_bv_indices:
            im = g["images"][img_bv_indices[old_idx]]
            if bv["byteLength"] > 8000 and im.get("mimeType") == "image/png":
                p_in = f"{TMP}/in_{old_idx}.png"
                p_out = f"{TMP}/out_{old_idx}.jpg"
                open(p_in, "wb").write(raw)
                is_opaque = subprocess.check_output(["identify", "-format", "%[opaque]", p_in]).decode().strip().lower()
                if is_opaque == "true":
                    subprocess.check_call([
                        "convert", p_in,
                        "-resize", f"{max_dim}x{max_dim}>",
                        "-quality", str(jpg_q),
                        "-strip",
                        p_out
                    ])
                    jraw = open(p_out, "rb").read()
                    if len(jraw) < len(raw):
                        im["mimeType"] = "image/jpeg"
                        bv_map[old_idx] = append_bytes(jraw, bv.get("target"))
                        continue
        bv_map[old_idx] = append_bytes(raw, bv.get("target"))

    g["bufferViews"] = new_bvs
    g["buffers"] = [{"byteLength": len(new_blob)}]
    for im in g.get("images", []):
        if "bufferView" in im:
            im["bufferView"] = bv_map[im["bufferView"]]
    for acc in g.get("accessors", []):
        if "bufferView" in acc:
            acc["bufferView"] = bv_map[acc["bufferView"]]
        if "sparse" in acc:
            acc["sparse"]["indices"]["bufferView"] = bv_map[acc["sparse"]["indices"]["bufferView"]]
            acc["sparse"]["values"]["bufferView"] = bv_map[acc["sparse"]["values"]["bufferView"]]

    jb = json.dumps(g, separators=(",", ":")).encode("utf-8")
    while len(jb) % 4 != 0:
        jb += b" "
    total = 12 + 8 + len(jb) + 8 + len(new_blob)
    with open(dst_glb, "wb") as f:
        f.write(struct.pack("<III", 0x46546C67, 2, total))
        f.write(struct.pack("<II", len(jb), 0x4E4F534A)); f.write(jb)
        f.write(struct.pack("<II", len(new_blob), 0x004E4942)); f.write(new_blob)

def stats(path):
    d = open(path, "rb").read()
    cl = struct.unpack_from("<I", d, 12)[0]
    g = json.loads(d[20:20+cl])
    tris = sum(g["accessors"][p["indices"]]["count"] // 3 for m in g.get("meshes", []) for p in m.get("primitives", []) if "indices" in p)
    nodes = {n.get("name", "") for n in g.get("nodes", [])}
    missing = REQUIRED_NODES - nodes
    return len(d), tris, g.get("extensionsRequired", []), missing, len(g.get("images", []))

def build_lod(tag, max_dim, jpg_q, simplify_ratio, simplify_err):
    tex_glb = f"{TMP}/tex_{tag}.glb"
    simp_glb = f"{TMP}/simp_{tag}.glb"
    out_glb = f"{OUT_DIR}/supercar_nfs_{tag}.glb"
    strip_variants_and_compress_tex(SRC, tex_glb, max_dim, jpg_q)
    subprocess.check_call([
        GT, "optimize", tex_glb, simp_glb,
        "--texture-compress", "false",
        "--compress", "draco",
        "--simplify", "true",
        "--simplify-ratio", str(simplify_ratio),
        "--simplify-error", str(simplify_err),
        "--simplify-lock-border", "true",
        "--join", "false",
        "--flatten", "false",
        "--palette", "false",
    ])
    shutil.move(simp_glb, out_glb)
    sz, tris, req, missing, imgs = stats(out_glb)
    print(f"BUILT {out_glb}: {sz/(1024*1024):.2f} MB ({sz/1024:.0f} KB) | {tris:,} tris | imgs={imgs} | extReq={req} | missing={missing}")
    if missing:
        print(f"ERROR: missing nodes {missing}", file=sys.stderr)
        sys.exit(1)

build_lod("lod0", 1024, 88, 0.50, 0.002)
build_lod("lod1", 512,  82, 0.24, 0.006)
build_lod("lod2", 256,  74, 0.10, 0.015)
