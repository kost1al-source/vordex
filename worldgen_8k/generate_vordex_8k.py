import os
import time
import numpy as np
from PIL import Image

OUT_DIR = r"c:\Users\babak\Desktop\Polit Mod\worldgen_8k\maps"
os.makedirs(OUT_DIR, exist_ok=True)

SIZE = 4032  # 4032 * 200% scale in WorldPainter = 8064x8064 (-4032 to +4032)


def make_value_noise(shape, grid_res, seed):
    """Fast tile-free bilinear/smoothstep interpolated multi-grid value noise in NumPy."""
    rng = np.random.default_rng(seed)
    h, w = shape
    grid = rng.random((grid_res + 2, grid_res + 2), dtype=np.float32)

    y = np.linspace(0.0, grid_res, h, endpoint=False, dtype=np.float32)
    x = np.linspace(0.0, grid_res, w, endpoint=False, dtype=np.float32)

    yi = y.astype(np.int32)
    xi = x.astype(np.int32)
    yf = y - yi
    xf = x - xi

    # Quintic smoothstep for artifact-free slopes
    uy = yf * yf * yf * (yf * (yf * 6.0 - 15.0) + 10.0)
    ux = xf * xf * xf * (xf * (xf * 6.0 - 15.0) + 10.0)

    c00 = grid[yi[:, None], xi[None, :]]
    c10 = grid[yi[:, None], xi[None, :] + 1]
    c01 = grid[yi[:, None] + 1, xi[None, :]]
    c11 = grid[yi[:, None] + 1, xi[None, :] + 1]

    nx0 = c00 + (c10 - c00) * ux[None, :]
    nx1 = c01 + (c11 - c01) * ux[None, :]
    return nx0 + (nx1 - nx0) * uy[:, None]


def fbm(shape, octaves, seed_base, ridged=False):
    """Multi-octave fBm or ridged multifractal."""
    total = np.zeros(shape, dtype=np.float32)
    amp = 1.0
    norm = 0.0
    for idx, res in enumerate(octaves):
        n = make_value_noise(shape, res, seed_base + idx * 97)
        if ridged:
            n = 1.0 - np.abs(n * 2.0 - 1.0)
            n = n * n
        total += n * amp
        norm += amp
        amp *= 0.5
    return total / norm


def main():
    t0 = time.time()
    print("Generating 8064x8064 procedural geopolitical terrain...")

    shape = (SIZE, SIZE)
    yy, xx = np.mgrid[0:SIZE, 0:SIZE].astype(np.float32)
    nx = (xx / SIZE) * 2.0 - 1.0  # -1 .. +1
    nz = (yy / SIZE) * 2.0 - 1.0  # -1 .. +1 (north = -1, south = +1)

    # Coordinate warp for natural coastlines & straits
    warp_x = (fbm(shape, [4, 10, 24], 101) - 0.5) * 0.28
    warp_z = (fbm(shape, [4, 10, 24], 202) - 0.5) * 0.28
    wx = nx + warp_x
    wz = nz + warp_z

    # Multi-continent landmass: 4 major continents + center archipelago + outer ocean border
    continents = np.zeros(shape, dtype=np.float32)
    centers = [
        (-0.46, -0.44, 0.44, 0.38),  # NW Northern continent
        (0.45, -0.40, 0.42, 0.36),   # NE Cold/Taiga continent
        (-0.44, 0.44, 0.42, 0.36),   # SW Temperate/Savanna continent
        (0.46, 0.42, 0.44, 0.38),    # SE Desert/Canyon continent
        (0.00, 0.02, 0.28, 0.24),    # Central strategic crossroads island
    ]
    for cx, cz, rx, rz in centers:
        d = np.sqrt(((wx - cx) / rx) ** 2 + ((wz - cz) / rz) ** 2)
        continents = np.maximum(continents, np.clip(1.0 - d, 0.0, 1.0))

    # Add coastline detail & islands
    coast_detail = fbm(shape, [6, 14, 32, 72], 303)
    land_mask = continents * 0.78 + coast_detail * 0.48 - 0.34

    # Smooth ocean edge falloff near map border (outer ~8%, applied only to land_mask, not ocean floor)
    edge_dist = np.maximum(np.abs(nx), np.abs(nz))
    edge_fade = np.clip((edge_dist - 0.84) / 0.14, 0.0, 1.0)
    edge_fade = edge_fade * edge_fade * (3.0 - 2.0 * edge_fade)
    land_mask -= edge_fade * 0.85

    # Mountain belts (ridged) vs broad vehicle-friendly plains
    ridge_noise = fbm(shape, [8, 22, 54, 128, 280], 404, ridged=True)
    belt_mask = np.clip((fbm(shape, [5, 13], 505) - 0.45) * 2.8, 0.0, 1.0)
    hills_noise = fbm(shape, [10, 28, 72, 180, 360], 606)

    # River channels carving through plains (fewer loops, smoother meanders)
    river_raw = np.abs(fbm(shape, [3, 8, 20], 707) - 0.5)
    river_cut = np.clip(1.0 - river_raw / 0.022, 0.0, 1.0)

    # Assemble physical height in blocks (-64 .. 319, sea level = 62)
    height = np.empty(shape, dtype=np.float32)

    is_land = land_mask > 0.0
    # Ocean floor: 28..61.5 (smoothly deepens away from shore)
    ocean_depth = np.clip(-land_mask * 2.6, 0.0, 1.0)
    ocean_h = 61.5 - ocean_depth * 32.0 + (hills_noise - 0.5) * 4.0

    # Land: 62.5 .. 225
    inland = np.clip(land_mask * 2.4, 0.0, 1.0)
    plains = 63.0 + inland * 12.0 + (hills_noise - 0.35) * 18.0
    mountains = np.power(ridge_noise, 1.6) * 145.0 * belt_mask * np.clip(inland * 1.4, 0.0, 1.0)
    land_h = plains + mountains

    # Apply rivers on non-mountainous terrain
    river_allow = is_land & (mountains < 28.0)
    land_h = np.where(river_allow, land_h - river_cut * np.maximum(0.0, land_h - 54.0) * 0.92, land_h)

    height = np.where(is_land, land_h, ocean_h)
    height = np.clip(height, -48.0, 280.0)

    # Compute local slope (max neighbor height diff in blocks)
    dy = np.abs(np.diff(height, axis=0, prepend=height[:1, :]))
    dx = np.abs(np.diff(height, axis=1, prepend=height[:, :1]))
    slope = np.maximum(dx, dy)

    # Climate maps: Temperature (North=-1 cold -> South=+1 hot) & Moisture
    temp_noise = (fbm(shape, [5, 14], 808) - 0.5) * 0.45
    temp = np.clip((nz * 0.5 + 0.5) + temp_noise - np.maximum(0.0, height - 95.0) / 140.0, 0.0, 1.0)
    moisture = np.clip(fbm(shape, [6, 16, 40], 909) + river_cut * 0.35, 0.0, 1.0)

    # Save 16-bit heightmap (mapped -64 .. 319 -> 0 .. 65535)
    h_norm = np.clip((height + 64.0) / (319.0 + 64.0), 0.0, 1.0)
    h_u16 = (h_norm * 65535.0).astype(np.uint16)
    Image.fromarray(h_u16).save(os.path.join(OUT_DIR, "heightmap.png"))

    # Classify terrain & biome masks (0=ocean, 1=beach, 2=snow_peak, 3=rock_peak,
    # 4=taiga_spruce, 5=snow_plains, 6=plains, 7=oak_forest, 8=roofed_forest,
    # 9=savanna, 10=desert, 11=badlands, 12=swamp)
    cat = np.zeros(shape, dtype=np.uint8)
    water = height < 62.0
    beach = (~water) & (height < 64.5) & (slope < 2.2)

    snow_peak = (~water) & ((height >= 155.0) | ((height >= 132.0) & (temp < 0.32)))
    rock_peak = (~water) & (~snow_peak) & ((height >= 118.0) | (slope >= 2.2))

    flat_land = (~water) & (~beach) & (~snow_peak) & (~rock_peak)

    # Biome distribution on flat/rolling land
    snow_plains = flat_land & (temp < 0.25) & (moisture < 0.52)
    taiga = flat_land & (temp < 0.34) & (~snow_plains)
    badlands = flat_land & (temp >= 0.72) & (moisture < 0.26) & (height > 74.0)
    desert = flat_land & (temp >= 0.66) & (moisture < 0.42) & (~badlands)
    savanna = flat_land & (temp >= 0.58) & (~desert) & (~badlands) & (moisture < 0.62)
    swamp = flat_land & (height < 67.5) & (moisture > 0.68) & (temp >= 0.34) & (temp < 0.66)
    roofed = flat_land & (temp >= 0.34) & (temp < 0.60) & (moisture >= 0.66) & (~swamp)
    oak = flat_land & (temp >= 0.34) & (temp < 0.66) & (moisture >= 0.46) & (~roofed) & (~swamp)
    plains = flat_land & (~snow_plains) & (~taiga) & (~badlands) & (~desert) & (~savanna) & (~swamp) & (~roofed) & (~oak)

    cat[beach] = 1
    cat[snow_peak] = 2
    cat[rock_peak] = 3
    cat[taiga] = 4
    cat[snow_plains] = 5
    cat[plains] = 6
    cat[oak] = 7
    cat[roofed] = 8
    cat[savanna] = 9
    cat[desert] = 10
    cat[badlands] = 11
    cat[swamp] = 12

    # Save category mask PNG for wpscript terrain/biome mapping
    Image.fromarray(cat, mode="L").save(os.path.join(OUT_DIR, "biomes_mask.png"))

    # Forest & object density noise (adds natural glades/clearings for tank maneuvers)
    glades = fbm(shape, [18, 46], 1111)
    gentle = slope < 1.8

    def save_layer(name, cond, strength=180):
        arr = np.zeros(shape, dtype=np.uint8)
        arr[cond] = strength
        Image.fromarray(arr, mode="L").save(os.path.join(OUT_DIR, f"{name}.png"))

    save_layer("layer_spruce", (cat == 4) & gentle & (glades > 0.44), 190)
    save_layer("layer_oak", (cat == 7) & gentle & (glades > 0.46), 185)
    save_layer("layer_roofed", (cat == 8) & gentle & (glades > 0.42), 205)
    save_layer("layer_savana", (cat == 9) & gentle & (glades > 0.56), 140)
    save_layer("layer_palm", ((cat == 1) & (temp > 0.56) & (glades > 0.62)) | ((cat == 10) & (river_cut > 0.25) & (glades > 0.5)), 160)
    save_layer("layer_swamp", (cat == 12) & gentle & (glades > 0.48), 170)
    save_layer("layer_badlands", (cat == 11) & gentle & (glades > 0.58), 140)
    save_layer("layer_rocks", ((cat == 3) | (cat == 6) | (cat == 9)) & (slope < 2.6) & (glades > 0.68), 135)

    # Generate 2016x2016 shaded preview image (hillshade + biome palette)
    step = 2
    c_sub = cat[::step, ::step]
    h_sub = height[::step, ::step]
    sx = np.diff(h_sub, axis=1, prepend=h_sub[:, :1])
    sy = np.diff(h_sub, axis=0, prepend=h_sub[:1, :])
    shade = np.clip(0.88 - sx * 0.08 - sy * 0.08, 0.45, 1.25)

    palette = np.array([
        [24, 62, 108],   # 0 ocean
        [218, 202, 148], # 1 beach
        [235, 242, 248], # 2 snow peak
        [108, 114, 122], # 3 rock peak
        [52, 92, 68],    # 4 taiga spruce
        [216, 228, 236], # 5 snow plains
        [106, 152, 74],  # 6 plains
        [68, 126, 56],   # 7 oak forest
        [44, 88, 42],    # 8 roofed forest
        [152, 146, 72],  # 9 savanna
        [214, 186, 116], # 10 desert
        [168, 92, 58],   # 11 badlands
        [58, 96, 78],    # 12 swamp
    ], dtype=np.float32)

    rgb = palette[c_sub]
    # Darken deep ocean slightly
    deep = np.clip((62.0 - h_sub) / 36.0, 0.0, 1.0)
    rgb[c_sub == 0] *= (1.0 - deep[c_sub == 0, None] * 0.42)
    rgb = np.clip(rgb * shade[:, :, None], 0, 255).astype(np.uint8)
    Image.fromarray(rgb, mode="RGB").save(os.path.join(OUT_DIR, "map_preview.png"))

    print(f"Done in {time.time() - t0:.1f}s -> {OUT_DIR}")


if __name__ == "__main__":
    main()
