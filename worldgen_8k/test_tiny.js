var plat = wp.getMapFormat().withId("org.pepsoft.anvil.1.19").go();
print("got plat");
var hm = wp.getHeightMap().fromFile("c:/Users/babak/Desktop/Polit Mod/worldgen_8k/maps/tiny.png").go();
print("got hm");
var w = wp.createWorld().fromHeightMap(hm).fromLevels(0, 255).toLevels(60, 70).withMapFormat(plat).go();
print("created world!");
