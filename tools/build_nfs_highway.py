#!/usr/bin/env python3
"""
Builds real, solid, volumetric 3D PBR highway architecture (NO flat cutouts, NO cardboard skylines)
for XOXO Drift (XOXO Studio) embedding real Poly Haven CC0 1K PBR textures (Albedo, Normal, ARM).
"""
import json, math, os, struct, subprocess

OUT_DIR = "app/src/main/assets/nfs/highway"
TEX_TMP = "/tmp/xoxo_hf_tex"
os.makedirs(OUT_DIR, exist_ok=True)
os.makedirs(TEX_TMP, exist_ok=True)

def prep_jpg(src, dst, max_size=1024, quality=85):
    subprocess.check_call(["convert", src, "-resize", f"{max_size}x{max_size}>", "-quality", str(quality), dst])
    return dst

# Compress Poly Haven CC0 packed ARM/ORM maps cleanly (1024px hero surfaces, 512px far props per optimization rule #3)
T = {
    "asphalt_a": prep_jpg("tools/raw_nfs/textures/asphalt_albedo.jpg", f"{TEX_TMP}/asphalt_a.jpg", 1024, 82),
    "asphalt_n": prep_jpg("tools/raw_nfs/textures/asphalt_normal.jpg", f"{TEX_TMP}/asphalt_n.jpg", 1024, 80),
    "asphalt_arm": prep_jpg("tools/raw_nfs/textures/asphalt_arm.jpg", f"{TEX_TMP}/asphalt_arm.jpg", 512, 78),
    "concrete_a": prep_jpg("tools/raw_nfs/textures/concrete_albedo.jpg", f"{TEX_TMP}/concrete_a.jpg", 512, 80),
    "concrete_n": prep_jpg("tools/raw_nfs/textures/concrete_normal.jpg", f"{TEX_TMP}/concrete_n.jpg", 512, 78),
    "tunnel_a": prep_jpg("tools/raw_nfs/textures_hf/tunnel_concrete_albedo.jpg", f"{TEX_TMP}/tunnel_a.jpg", 1024, 80),
    "tunnel_n": prep_jpg("tools/raw_nfs/textures_hf/tunnel_concrete_normal.jpg", f"{TEX_TMP}/tunnel_n.jpg", 512, 78),
    "tunnel_arm": prep_jpg("tools/raw_nfs/textures_hf/tunnel_concrete_arm.jpg", f"{TEX_TMP}/tunnel_arm.jpg", 512, 76),
    "metal_a": prep_jpg("tools/raw_nfs/textures_hf/bridge_metal_albedo.jpg", f"{TEX_TMP}/metal_a.jpg", 512, 80),
    "metal_n": prep_jpg("tools/raw_nfs/textures_hf/bridge_metal_normal.jpg", f"{TEX_TMP}/metal_n.jpg", 512, 76),
    "metal_arm": prep_jpg("tools/raw_nfs/textures_hf/bridge_metal_arm.jpg", f"{TEX_TMP}/metal_arm.jpg", 512, 76),
    "facade_a": prep_jpg("tools/raw_nfs/textures_hf/building_facade_albedo.jpg", f"{TEX_TMP}/facade_a.jpg", 512, 80),
    "facade_n": prep_jpg("tools/raw_nfs/textures_hf/building_facade_normal.jpg", f"{TEX_TMP}/facade_n.jpg", 512, 76),
    "facade_arm": prep_jpg("tools/raw_nfs/textures_hf/building_facade_arm.jpg", f"{TEX_TMP}/facade_arm.jpg", 512, 76),
}
GT_BIN = "/home/appuser/.npm/_npx/39bd747c6932aaf5/node_modules/.bin/gltf-transform"

class MeshBuf:
    def __init__(self):
        self.v = []
        self.n = []
        self.uv = []
        self.i = []

    def add_quad(self, p0, p1, p2, p3, nrm, u0=0.0, v0=0.0, u1=1.0, v1=1.0):
        base = len(self.v) // 3
        self.v += [*p0, *p1, *p2, *p3]
        self.n += [*nrm, *nrm, *nrm, *nrm]
        self.uv += [u0, v0, u1, v0, u1, v1, u0, v1]
        self.i += [base, base+1, base+2, base, base+2, base+3]

    def add_box(self, cx, cy, cz, sx, sy, sz, uv_scale=4.0, yaw=0.0):
        hx, hy, hz = sx * 0.5, sy * 0.5, sz * 0.5
        cyaw, syaw = math.cos(yaw), math.sin(yaw)
        def tx(x, y, z):
            return (cx + x * cyaw + z * syaw, cy + y, cz - x * syaw + z * cyaw)
        def rn(nx, ny, nz):
            return (nx * cyaw + nz * syaw, ny, -nx * syaw + nz * cyaw)
        faces = [
            # +Z front
            ((-hx,-hy, hz),( hx,-hy, hz),( hx, hy, hz),(-hx, hy, hz), (0,0,1), sx/uv_scale, sy/uv_scale),
            # -Z back
            (( hx,-hy,-hz),(-hx,-hy,-hz),(-hx, hy,-hz),( hx, hy,-hz), (0,0,-1), sx/uv_scale, sy/uv_scale),
            # +X right
            (( hx,-hy, hz),( hx,-hy,-hz),( hx, hy,-hz),( hx, hy, hz), (1,0,0), sz/uv_scale, sy/uv_scale),
            # -X left
            ((-hx,-hy,-hz),(-hx,-hy, hz),(-hx, hy, hz),(-hx, hy,-hz), (-1,0,0), sz/uv_scale, sy/uv_scale),
            # +Y top
            ((-hx, hy, hz),( hx, hy, hz),( hx, hy,-hz),(-hx, hy,-hz), (0,1,0), sx/uv_scale, sz/uv_scale),
            # -Y bottom
            ((-hx,-hy,-hz),( hx,-hy,-hz),( hx,-hy, hz),(-hx,-hy, hz), (0,-1,0), sx/uv_scale, sz/uv_scale),
        ]
        for a,b,c,d,nrm,uu,vv in faces:
            self.add_quad(tx(*a), tx(*b), tx(*c), tx(*d), rn(*nrm), 0,0, uu,vv)

    def add_cylinder(self, cx, y0, y1, cz, r, segs=8, uv_scale=4.0):
        for k in range(segs):
            a0 = k / segs * 2 * math.pi
            a1 = (k + 1) / segs * 2 * math.pi
            x0, z0 = cx + math.cos(a0)*r, cz + math.sin(a0)*r
            x1, z1 = cx + math.cos(a1)*r, cz + math.sin(a1)*r
            nx, nz = math.cos((a0+a1)*0.5), math.sin((a0+a1)*0.5)
            h = (y1 - y0) / uv_scale
            self.add_quad((x0,y0,z0),(x1,y0,z1),(x1,y1,z1),(x0,y1,z0),(nx,0,nz), k/segs, 0, (k+1)/segs, h)

def write_glb(out_path, name, parts):
    """parts: list of (MeshBuf, mat_dict, dict_of_tex_paths_or_None)"""
    bin_parts = []; bvs = []; accs = []
    images = []; textures = []; samplers = [{"magFilter": 9729, "minFilter": 9987, "wrapS": 10497, "wrapT": 10497}]
    img_cache = {}
    uses_emissive = False

    def add_b(b, target=None):
        while len(b) % 4 != 0: b += b'\x00'
        off = sum(len(x) for x in bin_parts)
        bin_parts.append(b)
        bv = {"buffer": 0, "byteOffset": off, "byteLength": len(b)}
        if target: bv["target"] = target
        bvs.append(bv)
        return len(bvs) - 1

    def get_tex(path):
        if path in img_cache: return img_cache[path]
        bv = add_b(open(path, 'rb').read())
        images.append({"bufferView": bv, "mimeType": "image/jpeg"})
        textures.append({"sampler": 0, "source": len(images) - 1})
        idx = len(textures) - 1
        img_cache[path] = idx
        return idx

    materials = []
    prims = []
    for mb, mcfg in parts:
        if not mb.i: continue
        xs, ys, zs = mb.v[0::3], mb.v[1::3], mb.v[2::3]
        pa = len(accs); accs.append({"bufferView": add_b(struct.pack('<'+'f'*len(mb.v), *mb.v), 34962), "componentType": 5126, "count": len(mb.v)//3, "type": "VEC3", "min": [min(xs),min(ys),min(zs)], "max": [max(xs),max(ys),max(zs)]})
        na = len(accs); accs.append({"bufferView": add_b(struct.pack('<'+'f'*len(mb.n), *mb.n), 34962), "componentType": 5126, "count": len(mb.n)//3, "type": "VEC3"})
        ua = len(accs); accs.append({"bufferView": add_b(struct.pack('<'+'f'*len(mb.uv), *mb.uv), 34962), "componentType": 5126, "count": len(mb.uv)//2, "type": "VEC2"})
        ia = len(accs); accs.append({"bufferView": add_b(struct.pack('<'+'I'*len(mb.i), *mb.i), 34963), "componentType": 5125, "count": len(mb.i), "type": "SCALAR"})

        pbr = {
            "baseColorFactor": list(mcfg.get("baseColor", (1,1,1,1))),
            "metallicFactor": mcfg.get("metallic", 0.0),
            "roughnessFactor": mcfg.get("roughness", 0.7),
        }
        if "albedo" in mcfg:
            pbr["baseColorTexture"] = {"index": get_tex(mcfg["albedo"])}
        if "arm" in mcfg:
            pbr["metallicRoughnessTexture"] = {"index": get_tex(mcfg["arm"])}
        mat = {"name": mcfg["name"], "pbrMetallicRoughness": pbr, "doubleSided": mcfg.get("doubleSided", False)}
        if "normal" in mcfg:
            mat["normalTexture"] = {"index": get_tex(mcfg["normal"]), "scale": mcfg.get("normalScale", 1.0)}
        if "emissive" in mcfg:
            mat["emissiveFactor"] = list(mcfg["emissive"])
            if mcfg.get("emissiveStrength", 1.0) > 1.0:
                uses_emissive = True
                mat["extensions"] = {"KHR_materials_emissive_strength": {"emissiveStrength": mcfg["emissiveStrength"]}}
        mid = len(materials)
        materials.append(mat)
        prims.append({"attributes": {"POSITION": pa, "NORMAL": na, "TEXCOORD_0": ua}, "indices": ia, "material": mid})

    blob = b"".join(bin_parts)
    gltf = {
        "asset": {"version": "2.0", "generator": "XOXO Studio Real 3D Highway Builder"},
        "scene": 0, "scenes": [{"nodes": [0]}],
        "nodes": [{"name": name, "mesh": 0}],
        "meshes": [{"name": name + "_mesh", "primitives": prims}],
        "materials": materials,
        "textures": textures,
        "images": images,
        "samplers": samplers if textures else [],
        "accessors": accs, "bufferViews": bvs,
        "buffers": [{"byteLength": len(blob)}]
    }
    if uses_emissive:
        gltf["extensionsUsed"] = ["KHR_materials_emissive_strength"]
    jb = json.dumps(gltf, separators=(',', ':')).encode('utf-8')
    while len(jb) % 4 != 0: jb += b' '
    total = 12 + 8 + len(jb) + 8 + len(blob)
    raw_path = f"{TEX_TMP}/{name}_raw.glb"
    with open(raw_path, 'wb') as f:
        f.write(struct.pack('<III', 0x46546C67, 2, total))
        f.write(struct.pack('<II', len(jb), 0x4E4F534A)); f.write(jb)
        f.write(struct.pack('<II', len(blob), 0x004E4942)); f.write(blob)
    # Apply real EXT_meshopt_compression + dedup + weld + prune via @gltf-transform/cli
    subprocess.check_call([
        GT_BIN, "optimize", raw_path, out_path,
        "--texture-compress", "false",
        "--compress", "draco",
        "--simplify", "false",
        "--join", "false",
        "--flatten", "false",
        "--palette", "false",
    ], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    opt_sz = os.path.getsize(out_path)
    tris = sum(len(mb.i)//3 for mb,_ in parts)
    print(f"Built {out_path:52s} | {total/1024:6.1f}KB -> {opt_sz/1024:6.1f}KB (Draco) | {tris:6d} tris")

# === Exact track centerline matching TrackDefinition.kt ===
HALF_X, HALF_Z, R = 48.0, 36.0, 18.0
SX, SZ = HALF_X - R, HALF_Z - R
pts = []
def add_arc(cx, cz, rad, a0, a1, n):
    for i in range(n):
        a = a0 + (a1 - a0) * (i / n)
        pts.append((cx + math.cos(a)*rad, cz + math.sin(a)*rad))

for i in range(16): pts.append((HALF_X, SZ + (-SZ - SZ)*(i/16)))
add_arc(SX, -SZ, R, 0.0, -math.pi/2, 16)
for i in range(20): pts.append((SX + (-SX - SX)*(i/20), -HALF_Z))
add_arc(-SX, -SZ, R, -math.pi/2, -math.pi, 16)
for i in range(16): pts.append((-HALF_X, -SZ + (SZ + SZ)*(i/16)))
add_arc(-SX, SZ, R, math.pi, math.pi/2, 16)
for i in range(20): pts.append((-SX + (SX + SX)*(i/20), HALF_Z))
add_arc(SX, SZ, R, math.pi/2, 0.0, 16)
N = len(pts)
ROAD_HW = 6.2

def frame_at(i):
    x, z = pts[i % N]
    px, pz = pts[(i - 1) % N]
    nx, nz = pts[(i + 1) % N]
    tx, tz = nx - px, nz - pz
    tl = math.hypot(tx, tz)
    tx, tz = tx/tl, tz/tl
    rx, rz = -tz, tx
    return x, z, tx, tz, rx, rz

# 1. REAL 3D WET ASPHALT ROADBED + BEVELED CONCRETE CURBS + EMBEDDED CAT'S-EYE STUDS
asph_mb, curb_mb, white_mb, stud_cyan_mb, stud_amber_mb = MeshBuf(), MeshBuf(), MeshBuf(), MeshBuf(), MeshBuf()
dist = 0.0
for i in range(N):
    x0, z0, tx0, tz0, rx0, rz0 = frame_at(i)
    x1, z1, tx1, tz1, rx1, rz1 = frame_at(i + 1)
    seg = math.hypot(x1 - x0, z1 - z0)
    v0, v1 = dist / 8.5, (dist + seg) / 8.5
    # Wet asphalt deck
    asph_mb.add_quad(
        (x0 - rx0*ROAD_HW, 0.0, z0 - rz0*ROAD_HW),
        (x0 + rx0*ROAD_HW, 0.0, z0 + rz0*ROAD_HW),
        (x1 + rx1*ROAD_HW, 0.0, z1 + rz1*ROAD_HW),
        (x1 - rx1*ROAD_HW, 0.0, z1 - rz1*ROAD_HW),
        (0, 1, 0), 0.0, v0, 1.5, v1
    )
    # Left & Right 3D raised concrete curbs (0.55m wide, 0.16m high beveled lip)
    for side in (-1.0, 1.0):
        inner = ROAD_HW * side
        outer = (ROAD_HW + 0.55) * side
        p_in0 = (x0 + rx0*inner, 0.0, z0 + rz0*inner)
        p_in1 = (x1 + rx1*inner, 0.0, z1 + rz1*inner)
        p_top0 = (x0 + rx0*(inner + 0.12*side), 0.16, z0 + rz0*(inner + 0.12*side))
        p_top1 = (x1 + rx1*(inner + 0.12*side), 0.16, z1 + rz1*(inner + 0.12*side))
        p_out0 = (x0 + rx0*outer, 0.16, z0 + rz0*outer)
        p_out1 = (x1 + rx1*outer, 0.16, z1 + rz1*outer)
        curb_mb.add_quad(p_in0, p_in1, p_top1, p_top0, (-rx0*side, 0.6, -rz0*side), v0, 0, v1, 0.3)
        curb_mb.add_quad(p_top0, p_top1, p_out1, p_out0, (0, 1, 0), v0, 0, v1, 0.4)

    # Dashed center lane markings (3D slightly raised strips)
    if i % 2 == 0:
        hw = 0.12
        white_mb.add_quad(
            (x0 - rx0*hw, 0.015, z0 - rz0*hw),
            (x0 + rx0*hw, 0.015, z0 + rz0*hw),
            (x1 + rx1*hw, 0.015, z1 + rz1*hw),
            (x1 - rx1*hw, 0.015, z1 - rz1*hw),
            (0, 1, 0), 0,0, 1,1
        )
    # Physical 3D reflective highway cat's-eye studs on shoulders
    if i % 2 == 0:
        stud_cyan_mb.add_box(x0 + rx0*(ROAD_HW-0.35), 0.03, z0 + rz0*(ROAD_HW-0.35), 0.16, 0.05, 0.22, yaw=math.atan2(tx0,tz0))
        stud_amber_mb.add_box(x0 - rx0*(ROAD_HW-0.35), 0.03, z0 - rz0*(ROAD_HW-0.35), 0.16, 0.05, 0.22, yaw=math.atan2(tx0,tz0))
    dist += seg

# Start/Finish checkered line (real physical alternating white blocks across x=48, z=0)
for ci in range(12):
    ox = HALF_X - ROAD_HW + (ci + 0.5) * (ROAD_HW * 2 / 12)
    if ci % 2 == 0:
        white_mb.add_box(ox, 0.012, -0.35, ROAD_HW*2/12 - 0.04, 0.02, 0.65)
    else:
        white_mb.add_box(ox, 0.012, 0.35, ROAD_HW*2/12 - 0.04, 0.02, 0.65)

write_glb(f"{OUT_DIR}/highway_roadbed.glb", "highway_roadbed", [
    (asph_mb, {"name": "wet_asphalt", "albedo": T["asphalt_a"], "normal": T["asphalt_n"], "arm": T["asphalt_arm"], "baseColor": (0.76, 0.78, 0.82, 1.0), "roughness": 0.19, "metallic": 0.08, "normalScale": 1.35}),
    (curb_mb, {"name": "curb_concrete", "albedo": T["concrete_a"], "normal": T["concrete_n"], "baseColor": (0.72, 0.72, 0.74, 1.0), "roughness": 0.72}),
    (white_mb, {"name": "lane_paint", "baseColor": (0.90, 0.90, 0.92, 1.0), "roughness": 0.40}),
    (stud_cyan_mb, {"name": "stud_cyan", "baseColor": (1.0, 0.72, 0.15, 1.0), "roughness": 0.18, "emissive": (1.0, 0.62, 0.08), "emissiveStrength": 4.2}),
    (stud_amber_mb, {"name": "stud_amber", "baseColor": (1.0, 0.48, 0.08, 1.0), "roughness": 0.18, "emissive": (1.0, 0.42, 0.06), "emissiveStrength": 4.0}),
])

# 2. REAL 3D EXTRUDED CONCRETE JERSEY BARRIERS + STEEL W-BEAM GUARDRAILS & H-POSTS
jersey_mb, steel_mb = MeshBuf(), MeshBuf()
dist = 0.0
for i in range(N):
    x0, z0, tx0, tz0, rx0, rz0 = frame_at(i)
    x1, z1, tx1, tz1, rx1, rz1 = frame_at(i + 1)
    seg = math.hypot(x1 - x0, z1 - z0)
    u0, u1 = dist / 4.0, (dist + seg) / 4.0
    for side in (-1.0, 1.0):
        # Solid trapezoidal Jersey barrier profile (r_off, y)
        base_r = (ROAD_HW + 0.65) * side
        prof = [
            (base_r, 0.0),
            (base_r + 0.08*side, 0.35),
            (base_r + 0.20*side, 1.05),
            (base_r + 0.46*side, 1.05),
            (base_r + 0.58*side, 0.35),
            (base_r + 0.66*side, 0.0),
        ]
        for k in range(len(prof) - 1):
            rA, yA = prof[k]; rB, yB = prof[k+1]
            # Normal pointing outward from profile
            dr = rB - rA; dy = yB - yA
            ln = math.hypot(dr, dy)
            nr, ny = dy / ln * (-side if k < 2 else side), -dr / ln if k == 2 else 0.25
            # simpler clean normals
            if k < 2: nrm = (-rx0*side, 0.25, -rz0*side)
            elif k == 2: nrm = (0.0, 1.0, 0.0)
            else: nrm = (rx0*side, 0.25, rz0*side)
            p0 = (x0 + rx0*rA, yA, z0 + rz0*rA)
            p1 = (x1 + rx1*rA, yA, z1 + rz1*rA)
            p2 = (x1 + rx1*rB, yB, z1 + rz1*rB)
            p3 = (x0 + rx0*rB, yB, z0 + rz0*rB)
            jersey_mb.add_quad(p0, p1, p2, p3, nrm, u0, yA*0.5, u1, yB*0.5)

        # Steel top crash rail mounted above Jersey barrier
        rail_r = base_r + 0.33 * side
        yaw = math.atan2(x1 - x0, z1 - z0)
        mx, mz = (x0 + x1)*0.5 + rx0*rail_r, (z0 + z1)*0.5 + rz0*rail_r
        steel_mb.add_box(mx, 1.38, mz, 0.16, 0.22, seg + 0.15, uv_scale=2.5, yaw=yaw)
        if i % 2 == 0:
            steel_mb.add_box(x0 + rx0*rail_r, 1.22, z0 + rz0*rail_r, 0.12, 0.45, 0.12, uv_scale=1.5, yaw=yaw)
    dist += seg

write_glb(f"{OUT_DIR}/highway_guardrails.glb", "highway_guardrails", [
    (jersey_mb, {"name": "jersey_concrete", "albedo": T["concrete_a"], "normal": T["concrete_n"], "baseColor": (0.62, 0.65, 0.70, 1.0), "roughness": 0.85, "doubleSided": True}),
    (steel_mb, {"name": "guardrail_steel", "albedo": T["metal_a"], "normal": T["metal_n"], "arm": T["metal_arm"], "baseColor": (0.76, 0.80, 0.86, 1.0), "metallic": 0.82, "roughness": 0.38}),
])

# 3. TWO REAL 3D VAULTED CONCRETE HIGHWAY TUNNELS (West straight + North straight!)
tun_conc_mb, tun_steel_mb, tun_light_mb, tun_warn_mb = MeshBuf(), MeshBuf(), MeshBuf(), MeshBuf()

def build_tunnel(cx_start, cz_start, cx_end, cz_end, inner_r=7.8, wall_thick=1.1, arch_segs=14):
    dx, dz = cx_end - cx_start, cz_end - cz_start
    length = math.hypot(dx, dz)
    tx, tz = dx / length, dz / length
    rx, rz = -tz, tx
    yaw = math.atan2(tx, tz)
    outer_r = inner_r + wall_thick
    slices = max(6, int(length / 4.0))

    # Vault inner + outer curved shell
    for s in range(slices):
        t0, t1 = s / slices, (s + 1) / slices
        pA = (cx_start + dx*t0, cz_start + dz*t0)
        pB = (cx_start + dx*t1, cz_start + dz*t1)
        for k in range(arch_segs):
            a0 = math.pi * (k / arch_segs)
            a1 = math.pi * ((k + 1) / arch_segs)
            ca0, sa0 = math.cos(a0), math.sin(a0)
            ca1, sa1 = math.cos(a1), math.sin(a1)
            # Inner vault (normals inward toward road)
            vi0 = (pA[0] + rx*ca0*inner_r, sa0*inner_r*0.86, pA[1] + rz*ca0*inner_r)
            vi1 = (pB[0] + rx*ca0*inner_r, sa0*inner_r*0.86, pB[1] + rz*ca0*inner_r)
            vi2 = (pB[0] + rx*ca1*inner_r, sa1*inner_r*0.86, pB[1] + rz*ca1*inner_r)
            vi3 = (pA[0] + rx*ca1*inner_r, sa1*inner_r*0.86, pA[1] + rz*ca1*inner_r)
            nm_in = (-rx*(ca0+ca1)*0.5, -(sa0+sa1)*0.5, -rz*(ca0+ca1)*0.5)
            tun_conc_mb.add_quad(vi0, vi3, vi2, vi1, nm_in, t0*length/6, k/arch_segs*3, t1*length/6, (k+1)/arch_segs*3)

            # Outer concrete shell (normals outward)
            vo0 = (pA[0] + rx*ca0*outer_r, sa0*outer_r*0.88, pA[1] + rz*ca0*outer_r)
            vo1 = (pB[0] + rx*ca0*outer_r, sa0*outer_r*0.88, pB[1] + rz*ca0*outer_r)
            vo2 = (pB[0] + rx*ca1*outer_r, sa1*outer_r*0.88, pB[1] + rz*ca1*outer_r)
            vo3 = (pA[0] + rx*ca1*outer_r, sa1*outer_r*0.88, pA[1] + rz*ca1*outer_r)
            nm_out = (rx*(ca0+ca1)*0.5, (sa0+sa1)*0.5, rz*(ca0+ca1)*0.5)
            tun_conc_mb.add_quad(vo0, vo1, vo2, vo3, nm_out, t0*length/6, k/arch_segs*3, t1*length/6, (k+1)/arch_segs*3)

    # Solid concrete entrance & exit portal headwalls (rectangular collar framing the arch!)
    for end_t, sign in ((0.0, -1.0), (1.0, 1.0)):
        px, pz = cx_start + dx*end_t, cz_start + dz*end_t
        # Top concrete lintel beam
        tun_conc_mb.add_box(px, outer_r*0.86 + 0.5, pz, outer_r*2.25, 1.6, 1.4, uv_scale=4.0, yaw=yaw)
        # Side buttress columns
        for side in (-1.0, 1.0):
            tun_conc_mb.add_box(px + rx*side*(inner_r + 0.9), outer_r*0.44, pz + rz*side*(inner_r + 0.9), 1.9, outer_r*0.88, 1.5, uv_scale=4.0, yaw=yaw)
        # Illuminated clearance bar above portal mouth
        tun_warn_mb.add_box(px + tx*sign*0.72, inner_r*0.86 + 0.05, pz + tz*sign*0.72, 11.2, 0.28, 0.22, yaw=yaw)

    # Internal protruding structural concrete ribs & overhead LED ceiling light housings
    rib_count = max(3, int(length / 6.5))
    for r_idx in range(1, rib_count):
        t = r_idx / rib_count
        px, pz = cx_start + dx*t, cz_start + dz*t
        for side in (-1.0, 1.0):
            tun_steel_mb.add_box(px + rx*side*(inner_r - 0.15), 2.8, pz + rz*side*(inner_r - 0.15), 0.35, 5.4, 0.45, yaw=yaw)
        # Ceiling LED fixture bar
        tun_steel_mb.add_box(px, inner_r*0.82 + 0.12, pz, 2.8, 0.22, 0.55, yaw=yaw)
        tun_light_mb.add_box(px, inner_r*0.82 - 0.02, pz, 2.5, 0.10, 0.36, yaw=yaw)
        # Side amber tunnel safety wall lights
        for side in (-1.0, 1.0):
            tun_warn_mb.add_box(px + rx*side*(inner_r - 0.35), 2.2, pz + rz*side*(inner_r - 0.35), 0.10, 0.18, 1.4, yaw=yaw)

# Tunnel 1: West Straight (x = -48, z = -19 -> +19, 38m long real vaulted tunnel!)
build_tunnel(-48.0, -19.0, -48.0, 19.0)
# Tunnel 2: North Straight (z = -36, x = -22 -> +12, 34m long real vaulted tunnel!)
build_tunnel(-22.0, -36.0, 12.0, -36.0)

write_glb(f"{OUT_DIR}/highway_tunnels.glb", "highway_tunnels", [
    (tun_conc_mb, {"name": "tunnel_concrete", "albedo": T["tunnel_a"], "normal": T["tunnel_n"], "arm": T["tunnel_arm"], "baseColor": (0.62, 0.65, 0.70, 1.0), "roughness": 0.88}),
    (tun_steel_mb, {"name": "tunnel_steel", "albedo": T["metal_a"], "normal": T["metal_n"], "arm": T["metal_arm"], "baseColor": (0.42, 0.45, 0.50, 1.0), "metallic": 0.85, "roughness": 0.40}),
    (tun_light_mb, {"name": "tunnel_led_white", "baseColor": (0.95, 0.98, 1.0, 1.0), "roughness": 0.2, "emissive": (0.92, 0.97, 1.0), "emissiveStrength": 6.0}),
    (tun_warn_mb, {"name": "tunnel_led_amber", "baseColor": (1.0, 0.62, 0.15, 1.0), "roughness": 0.2, "emissive": (1.0, 0.58, 0.12), "emissiveStrength": 5.2}),
])

# 4. REAL 3D OVERPASS BRIDGES + START/FINISH STEEL LATTICE GANTRY
br_conc_mb, br_steel_mb, br_glow_mb, br_red_mb = MeshBuf(), MeshBuf(), MeshBuf(), MeshBuf()

def build_overpass(cx, cz, yaw_deg, span=26.0, deck_w=9.5, clear_h=7.4):
    yaw = math.radians(yaw_deg)
    rx, rz = math.cos(yaw), -math.sin(yaw)
    # Main concrete box-girder deck spanning across highway
    br_conc_mb.add_box(cx, clear_h + 0.9, cz, span, 1.8, deck_w, uv_scale=6.0, yaw=yaw)
    # Side bridge parapet walls
    for side in (-1.0, 1.0):
        ox, oz = -math.sin(yaw)*side*(deck_w*0.5 - 0.3), math.cos(yaw)*side*(deck_w*0.5 - 0.3)
        br_conc_mb.add_box(cx + ox, clear_h + 2.35, cz + oz, span, 1.2, 0.6, uv_scale=5.0, yaw=yaw)
        br_steel_mb.add_box(cx + ox, clear_h + 3.15, cz + oz, span, 0.35, 0.18, uv_scale=4.0, yaw=yaw)
    # Solid twin concrete bridge piers outside guardrails
    for side in (-1.0, 1.0):
        px, pz = cx + rx*side*(span*0.40), cz + rz*side*(span*0.40)
        br_conc_mb.add_box(px, clear_h*0.5, pz, 2.2, clear_h, deck_w*0.72, uv_scale=4.5, yaw=yaw)
        # Heavy steel cross-head bearing
        br_steel_mb.add_box(px, clear_h - 0.25, pz, 2.6, 0.55, deck_w*0.78, uv_scale=3.0, yaw=yaw)
    # Illuminated under-deck clearance strip
    br_glow_mb.add_box(cx, clear_h - 0.06, cz, 12.6, 0.14, 0.35, yaw=yaw)

# Bridge 1 spanning East straight ahead of start line (x=48, z=-14)
build_overpass(48.0, -14.0, 0.0, span=26.0, deck_w=9.0, clear_h=7.4)
# Bridge 2 spanning South straight (x=4, z=36)
build_overpass(4.0, 36.0, 90.0, span=26.0, deck_w=10.0, clear_h=7.6)

# Start/Finish 3D steel lattice highway gantry at (x=48, z=0)
gx, gz = 48.0, 0.0
for side in (-1.0, 1.0):
    br_conc_mb.add_box(gx + side*8.2, 0.6, gz, 1.6, 1.2, 1.6, uv_scale=2.0)
    br_steel_mb.add_box(gx + side*8.2, 4.4, gz, 0.65, 7.2, 0.65, uv_scale=2.5)
# Upper & lower horizontal truss chords
br_steel_mb.add_box(gx, 7.6, gz, 17.6, 0.42, 0.85, uv_scale=3.0)
br_steel_mb.add_box(gx, 8.7, gz, 17.6, 0.42, 0.85, uv_scale=3.0)
for xi in range(-7, 8, 2):
    br_steel_mb.add_box(gx + xi, 8.15, gz, 0.22, 1.1, 0.72, uv_scale=1.5)
# Overhead illuminated XOXO start light pods (5 glowing race beacons)
for li in range(-2, 3):
    br_steel_mb.add_box(gx + li*1.9, 7.2, gz + 0.45, 0.75, 0.75, 0.45, uv_scale=1.5)
    br_red_mb.add_box(gx + li*1.9, 7.2, gz + 0.68, 0.52, 0.52, 0.08, uv_scale=1.0)
br_glow_mb.add_box(gx, 8.15, gz + 0.46, 11.5, 0.22, 0.08)

write_glb(f"{OUT_DIR}/highway_bridges_gantry.glb", "highway_bridges_gantry", [
    (br_conc_mb, {"name": "bridge_concrete", "albedo": T["concrete_a"], "normal": T["concrete_n"], "baseColor": (0.60, 0.63, 0.68, 1.0), "roughness": 0.86}),
    (br_steel_mb, {"name": "bridge_steel", "albedo": T["metal_a"], "normal": T["metal_n"], "arm": T["metal_arm"], "baseColor": (0.55, 0.58, 0.64, 1.0), "metallic": 0.86, "roughness": 0.36}),
    (br_glow_mb, {"name": "bridge_led_cyan", "baseColor": (0.0, 0.92, 1.0, 1.0), "roughness": 0.2, "emissive": (0.0, 0.90, 1.0), "emissiveStrength": 5.5}),
    (br_red_mb, {"name": "start_led_red", "baseColor": (1.0, 0.16, 0.26, 1.0), "roughness": 0.2, "emissive": (1.0, 0.15, 0.25), "emissiveStrength": 6.5}),
])

# 5. REAL 3D SCULPTED STREET LAMPS (open-air highway segments only — skip inside tunnels!)
lamp_steel_mb, lamp_bulb_mb = MeshBuf(), MeshBuf()
lamp_positions = [
    # East straight outside bridge
    (48.0+8.4, 10.0, -90), (48.0-8.4, 10.0, 90),
    (48.0+8.4, -2.0, -90),
    # South straight
    (-22.0, 36.0+8.4, 180), (-8.0, 36.0+8.4, 180), (16.0, 36.0+8.4, 180), (28.0, 36.0+8.4, 180),
    (-14.0, 36.0-8.4, 0), (18.0, 36.0-8.4, 0),
    # North open section right of tunnel
    (22.0, -36.0-8.4, 0), (30.0, -36.0-8.4, 0),
    # Outer curved sweeping ramps (corner lamps!)
    (44.0, -33.0, -135), (-44.0, -33.0, 135), (-44.0, 33.0, 45), (44.0, 33.0, -45),
]
for lx, lz, lyaw_deg in lamp_positions:
    yaw = math.radians(lyaw_deg)
    fx, fz = math.sin(yaw), math.cos(yaw)
    lamp_steel_mb.add_cylinder(lx, 0.0, 0.55, lz, 0.30, segs=6)
    lamp_steel_mb.add_cylinder(lx, 0.55, 7.6, lz, 0.14, segs=6)
    # Angled cantilevered arm + luminaire head pointing toward highway
    lamp_steel_mb.add_box(lx + fx*1.5, 7.55, lz + fz*1.5, 0.16, 0.16, 3.2, yaw=yaw)
    lamp_steel_mb.add_box(lx + fx*3.0, 7.45, lz + fz*3.0, 0.55, 0.22, 1.05, yaw=yaw)
    lamp_bulb_mb.add_box(lx + fx*3.0, 7.31, lz + fz*3.0, 0.42, 0.06, 0.85, yaw=yaw)

write_glb(f"{OUT_DIR}/highway_street_lamps.glb", "highway_street_lamps", [
    (lamp_steel_mb, {"name": "lamp_galv_steel", "albedo": T["metal_a"], "normal": T["metal_n"], "arm": T["metal_arm"], "baseColor": (0.62, 0.66, 0.72, 1.0), "metallic": 0.88, "roughness": 0.38}),
    (lamp_bulb_mb, {"name": "lamp_sodium_led", "baseColor": (1.0, 0.90, 0.72, 1.0), "roughness": 0.2, "emissive": (1.0, 0.84, 0.58), "emissiveStrength": 6.5}),
])

# 6. REAL 3D VOLUMETRIC URBAN TOWERS & INDUSTRIAL BUILDINGS (zero flat skylines!)
bldg_mb, bldg_trim_mb, win_amber_mb, win_cyan_mb, beacon_mb = MeshBuf(), MeshBuf(), MeshBuf(), MeshBuf(), MeshBuf()
towers = [
    # (cx, cz, width, depth, height, yaw_deg) — all cleanly outside track footprint!
    (82, -48, 22, 20, 48, 0), (84, -12, 20, 26, 62, 0), (84, 24, 22, 24, 42, 0), (76, 56, 26, 20, 52, 12),
    (36, 70, 24, 22, 58, 0), (-6, 72, 28, 20, 46, 0), (-48, 70, 24, 22, 66, -8),
    (-82, 36, 22, 24, 54, 0), (-84, -8, 20, 28, 70, 0), (-80, -48, 24, 22, 44, 10),
    (-38, -72, 28, 20, 60, 0), (6, -72, 24, 22, 74, 0), (48, -70, 26, 22, 50, -6),
    # Infield realistic low-rise parking garage + control tower + industrial plant (real parallax inside loop!)
    (0, 0, 28, 16, 14, 0), (22, -4, 12, 12, 26, 0), (-20, 4, 16, 12, 11, 0),
]
for idx, (bx, bz, bw, bd, bh, byaw) in enumerate(towers):
    yaw = math.radians(byaw)
    bldg_mb.add_box(bx, bh*0.5, bz, bw, bh, bd, uv_scale=8.0, yaw=yaw)
    # Stepped rooftop mechanical penthouse + steel parapet cap
    bldg_trim_mb.add_box(bx, bh + 0.5, bz, bw + 0.8, 1.0, bd + 0.8, uv_scale=6.0, yaw=yaw)
    bldg_trim_mb.add_box(bx, bh + 2.4, bz, bw*0.45, 3.0, bd*0.45, uv_scale=4.0, yaw=yaw)
    # Recessed horizontal illuminated window bands wrapped around all 4 sides
    wmb = win_cyan_mb if idx % 2 == 0 else win_amber_mb
    levels = max(2, int(bh / 8.5))
    for lv in range(1, levels):
        wy = lv * 8.0
        wmb.add_box(bx, wy, bz, bw + 0.18, 1.15, bd - 2.2, yaw=yaw)
        wmb.add_box(bx, wy, bz, bw - 2.2, 1.15, bd + 0.18, yaw=yaw)
    # Rooftop aviation warning beacon on taller towers
    if bh >= 40:
        beacon_mb.add_box(bx, bh + 4.4, bz, 0.85, 0.85, 0.85)

write_glb(f"{OUT_DIR}/highway_city_blocks.glb", "highway_city_blocks", [
    (bldg_mb, {"name": "tower_facade", "albedo": T["facade_a"], "normal": T["facade_n"], "arm": T["facade_arm"], "baseColor": (0.58, 0.60, 0.64, 1.0), "roughness": 0.62, "metallic": 0.12}),
    (bldg_trim_mb, {"name": "tower_steel_trim", "albedo": T["metal_a"], "normal": T["metal_n"], "arm": T["metal_arm"], "baseColor": (0.38, 0.40, 0.44, 1.0), "metallic": 0.85, "roughness": 0.32}),
    (win_amber_mb, {"name": "window_amber", "baseColor": (0.82, 0.66, 0.48, 1.0), "roughness": 0.14, "metallic": 0.72, "emissive": (1.0, 0.68, 0.32), "emissiveStrength": 2.2}),
    (win_cyan_mb, {"name": "window_cyan", "baseColor": (0.32, 0.46, 0.62, 1.0), "roughness": 0.12, "metallic": 0.82, "emissive": (0.28, 0.55, 0.85), "emissiveStrength": 1.6}),
    (beacon_mb, {"name": "aviation_beacon", "baseColor": (1.0, 0.14, 0.16, 1.0), "roughness": 0.2, "emissive": (1.0, 0.12, 0.14), "emissiveStrength": 5.5}),
])

# 7. SOLID CONTINUOUS WET GROUND DECK
gnd_mb = MeshBuf()
gnd_mb.add_quad((-220, -0.06, -200), (220, -0.06, -200), (220, -0.06, 200), (-220, -0.06, 200), (0, 1, 0), 0,0, 44,40)
write_glb(f"{OUT_DIR}/highway_ground.glb", "highway_ground", [
    (gnd_mb, {"name": "wet_ground_asphalt", "albedo": T["asphalt_a"], "normal": T["asphalt_n"], "arm": T["asphalt_arm"], "baseColor": (0.22, 0.25, 0.30, 1.0), "roughness": 0.38, "metallic": 0.08, "doubleSided": True}),
])

# 8. REAL 3D PBR GARAGE BAY FOR 16:9 LOBBY SHOWROOM (golden-orange glowing turntable ring per reference!)
gar_flr, gar_wall, gar_steel, gar_amber, gar_warm = MeshBuf(), MeshBuf(), MeshBuf(), MeshBuf(), MeshBuf()
# Wet dark asphalt floor
gar_flr.add_quad((-11, 0.0, -10), (11, 0.0, -10), (11, 0.0, 10), (-11, 0.0, 10), (0, 1, 0), 0,0, 4.5,4.0)
# Enclosed concrete rear & side walls + ceiling deck
gar_wall.add_box(0, 3.0, -6.5, 22.0, 6.0, 0.6, uv_scale=4.0)
gar_wall.add_box(-9.5, 3.0, 0.0, 0.6, 6.0, 14.0, uv_scale=4.0)
gar_wall.add_box(9.5, 3.0, 0.0, 0.6, 6.0, 14.0, uv_scale=4.0)
gar_wall.add_box(0, 6.1, -0.5, 20.0, 0.5, 14.0, uv_scale=5.0)
# Structural steel I-beam columns + overhead light truss
for px in (-6.0, -2.0, 2.0, 6.0):
    gar_steel.add_box(px, 3.0, -6.05, 0.42, 6.0, 0.42, uv_scale=2.0)
for px in (-6.0, 0.0, 6.0):
    gar_steel.add_box(px, 5.7, -0.5, 0.32, 0.35, 13.0, uv_scale=3.0)
# Overhead crisp studio white LED strips (car clearcoat specular ribbons!)
for lx in (-2.8, 0.0, 2.8):
    gar_warm.add_box(lx, 5.72, 0.0, 0.36, 0.08, 7.2)
# Subtle warm amber wall horizon bar behind car
gar_amber.add_box(0.0, 0.28, -6.12, 16.0, 0.12, 0.12)
# Signature glowing circular amber-orange turntable ring (flat emissive annulus + metallic bezel!)
ring_segs = 48
r_in, r_out, ry = 3.08, 3.24, 0.032
for k in range(ring_segs):
    a0 = (k / ring_segs) * 2.0 * math.pi
    a1 = ((k + 1) / ring_segs) * 2.0 * math.pi
    c0, s0 = math.cos(a0), math.sin(a0)
    c1, s1 = math.cos(a1), math.sin(a1)
    gar_amber.add_quad(
        (c0 * r_in, ry, s0 * r_in),
        (c0 * r_out, ry, s0 * r_out),
        (c1 * r_out, ry, s1 * r_out),
        (c1 * r_in, ry, s1 * r_in),
        (0, 1, 0), 0,0, 1,1
    )
# Metallic turntable outer curb collar
gar_steel.add_cylinder(0.0, 0.0, 0.045, 0.0, 3.32, segs=48)

write_glb(f"{OUT_DIR}/garage_bay_3d.glb", "garage_bay_3d", [
    (gar_flr, {"name": "garage_wet_floor", "albedo": T["asphalt_a"], "normal": T["asphalt_n"], "arm": T["asphalt_arm"], "baseColor": (0.22, 0.24, 0.28, 1.0), "roughness": 0.12, "metallic": 0.22, "normalScale": 0.85}),
    (gar_wall, {"name": "garage_concrete_wall", "albedo": T["tunnel_a"], "normal": T["tunnel_n"], "arm": T["tunnel_arm"], "baseColor": (0.34, 0.36, 0.41, 1.0), "roughness": 0.76}),
    (gar_steel, {"name": "garage_steel", "albedo": T["metal_a"], "normal": T["metal_n"], "arm": T["metal_arm"], "baseColor": (0.22, 0.25, 0.30, 1.0), "metallic": 0.90, "roughness": 0.28}),
    (gar_warm, {"name": "garage_led_warm", "baseColor": (1.0, 0.97, 0.92, 1.0), "roughness": 0.1, "emissive": (1.0, 0.96, 0.90), "emissiveStrength": 6.5}),
    (gar_amber, {"name": "garage_led_amber", "baseColor": (1.0, 0.62, 0.05, 1.0), "roughness": 0.1, "emissive": (1.0, 0.56, 0.04), "emissiveStrength": 7.0}),
])
