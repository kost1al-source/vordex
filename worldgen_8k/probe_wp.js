var candidates = [
  "org.pepsoft.anvil.1.20.5",
  "org.pepsoft.anvil.1.19",
  "org.pepsoft.anvil.1.18",
  "org.pepsoft.anvil.1.17",
  "org.pepsoft.anvil.1.15"
];
for (var i = 0; i < candidates.length; i++) {
  try {
    var plat = wp.getMapFormat().withId(candidates[i]).go();
    print("FOUND PLATFORM: " + plat.id + " | " + plat.displayName);
  } catch (e) {
    print("MISS: " + candidates[i]);
  }
}
var Terrain = Java.type("org.pepsoft.worldpainter.Terrain");
var ts = Terrain.VALUES;
for (var k = 0; k < Math.min(ts.length, 45); k++) {
  print("TERRAIN " + k + ": " + ts[k].name());
}
var l = wp.getLayer().fromFile("c:/Users/babak/Desktop/Polit Mod/worldgen_8k/assets/worldpainter-trees/spruce - by sijmen_v_b.layer").go();
print("Loaded layer: " + l.getName());
