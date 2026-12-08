var MAPS = "c:/Users/babak/Desktop/Polit Mod/worldgen_8k/maps/";
var LAYERS = "c:/Users/babak/Desktop/Polit Mod/worldgen_8k/assets/worldpainter-trees/";
var OUT_WORLD = "c:/Users/babak/Desktop/Polit Mod/worldgen_8k/Vordex_8K.world";
var EXPORT_DIR = "C:/Users/babak/Desktop";

var Biome = Java.type("org.pepsoft.worldpainter.layers.Biome");
var Caverns = Java.type("org.pepsoft.worldpainter.layers.Caverns");
var Chasms = Java.type("org.pepsoft.worldpainter.layers.Chasms");
var Populate = Java.type("org.pepsoft.worldpainter.layers.Populate");

print("[1/6] Importing 16-bit heightmap (8064x8064 direct 1:1)...");
var plat = wp.getMapFormat().withId("org.pepsoft.anvil.1.19").go();
var hm = wp.getHeightMap().fromFile(MAPS + "heightmap.png").go();
var world = wp.createWorld()
  .fromHeightMap(hm)
  .shift(-4032, -4032)
  .fromLevels(0, 65535)
  .toLevels(-64, 319)
  .withWaterLevel(62)
  .withLowerBuildLimit(-64)
  .withUpperBuildLimit(320)
  .withMapFormat(plat)
  .go();

world.setName("Vordex_8K");
world.setSpawnPoint(new java.awt.Point(0, 0));

print("[2/6] Applying terrain materials from biomes_mask.png...");
var bMask = wp.getHeightMap().fromFile(MAPS + "biomes_mask.png").go();
var terrainPairs = [
  [1, 36],  // beach -> BEACHES
  [2, 40],  // snow_peak -> DEEP_SNOW
  [3, 29],  // rock_peak -> ROCK
  [4, 4],   // taiga -> PODZOL
  [5, 39],  // snow_plains -> SNOW
  [6, 0],   // plains -> GRASS
  [7, 0],   // oak -> GRASS
  [8, 0],   // roofed -> GRASS
  [9, 0],   // savanna -> GRASS
  [10, 7],  // desert -> DESERT
  [11, 9],  // badlands -> MESA
  [12, 0]   // swamp -> GRASS
];
for (var i = 0; i < terrainPairs.length; i++) {
  var catId = terrainPairs[i][0];
  var terId = terrainPairs[i][1];
  wp.applyHeightMap(bMask)
    .toWorld(world)
    .shift(-4032, -4032)
    .fromLevel(catId)
    .toTerrain(terId)
    .go();
}

print("[3/6] Applying Minecraft 1.20.1 biomes...");
var biomePairs = [
  [0, 0],     // Ocean
  [1, 16],    // Beach
  [2, 251],   // Jagged Peaks
  [3, 254],   // Stony Peaks
  [4, 5],     // Taiga
  [5, 12],    // Snowy Plains
  [6, 1],     // Plains
  [7, 4],     // Forest
  [8, 29],    // Dark Forest
  [9, 35],    // Savanna
  [10, 2],    // Desert
  [11, 37],   // Badlands
  [12, 6]     // Swamp
];
for (var j = 0; j < biomePairs.length; j++) {
  var cId = biomePairs[j][0];
  var bId = biomePairs[j][1];
  wp.applyHeightMap(bMask)
    .toWorld(world)
    .shift(-4032, -4032)
    .applyToLayer(Biome.INSTANCE)
    .fromLevel(cId)
    .toLevel(bId)
    .go();
}

print("[4/6] Applying custom schematic tree & rock layers...");
var layerSpecs = [
  ["layer_spruce.png",   "spruce - by sijmen_v_b.layer"],
  ["layer_oak.png",      "lush oak - by sijmen_v_b.layer"],
  ["layer_roofed.png",   "roofed Forest - by sijmen_v_b.layer"],
  ["layer_savana.png",   "savana - by sijmen_v_b.layer"],
  ["layer_palm.png",     "palm trees - by sijmen_v_b.layer"],
  ["layer_swamp.png",    "Swamp - by sijmen_v_b.layer"],
  ["layer_badlands.png", "Dead trees - by sijmen_v_b.layer"],
  ["layer_rocks.png",    "rocks and bushes - by sijmen_v_b.layer"]
];
for (var k = 0; k < layerSpecs.length; k++) {
  var maskPath = MAPS + layerSpecs[k][0];
  var layerPath = LAYERS + layerSpecs[k][1];
  var lyr = wp.getLayer().fromFile(layerPath).go();
  var lMask = wp.getHeightMap().fromFile(maskPath).go();
  wp.applyHeightMap(lMask)
    .toWorld(world)
    .shift(-4032, -4032)
    .applyToLayer(lyr)
    .fromLevels(0, 255)
    .toLevels(0, 15)
    .go();
}

print("[5/6] Applying Caverns, Chasms, and Populate (mod ores/caves/structures)...");
var landFilter = wp.createFilter().onlyOnLand().go();
wp.applyLayer(Caverns.INSTANCE)
  .toWorld(world)
  .withFilter(landFilter)
  .toLevel(6)
  .go();
wp.applyLayer(Chasms.INSTANCE)
  .toWorld(world)
  .withFilter(landFilter)
  .toLevel(3)
  .go();
wp.applyLayer(Populate.INSTANCE)
  .toWorld(world)
  .toLevel(1)
  .go();

print("[6/6] Saving .world and exporting Minecraft map to " + EXPORT_DIR + "/Vordex_8K ...");
wp.saveWorld(world).toFile(OUT_WORLD).go();
wp.exportWorld(world).toDirectory(EXPORT_DIR).go();
print("ALL DONE!");
