var plat = wp.getMapFormat().withId("org.pepsoft.anvil.1.19").go();
var hm = wp.getHeightMap().fromFile("c:/Users/babak/Desktop/Polit Mod/worldgen_8k/maps/map_preview.png").go();
var w = wp.createWorld().fromHeightMap(hm).fromLevels(0, 255).toLevels(60, 70).withMapFormat(plat).go();
var names = ["Ocean","Plains","Desert","Forest","Taiga","Swamp","Snowy Plains","Beach","Dark Forest","Savanna","Badlands","Stony Peaks","Snowy Slopes","Jagged Peaks"];
for (var i = 0; i < names.length; i++) {
  try {
    var id = wp.getBiomeId().fromWorld(w).withName(names[i]).go();
    print("BIOME '" + names[i] + "' = " + id);
  } catch (e) {
    print("MISS '" + names[i] + "': " + e);
  }
}
