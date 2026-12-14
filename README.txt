THE HOLLOW HOST - Forge 1.20.1 horror mod (source)

BUILD (needs JDK 17):
 1. Download the Forge 1.20.1 MDK (47.3.0 or any 47.x) from files.minecraftforge.net and unzip it.
 2. Delete the MDK's src/ folder and its gradle.properties.
 3. Copy this project's src/ folder and gradle.properties into the MDK folder.
 4. Run:  gradlew build        (Windows)   |   ./gradlew build   (Mac/Linux)
 5. Your mod is build/libs/hollowhost-1.0.0.jar. Drag it into your Forge 1.20.1 instance in Modrinth App.

TEST COMMANDS (need cheats):
 /hollowhost house   builds the house 18 blocks north of you (also generates naturally in plains/forest/taiga)
 /hollowhost hunt    flags you as hunted and sends him after you immediately

TWEAKS: speeds are constants at the top of HollowManEntity.java; house rarity is "chance" in
data/hollowhost/worldgen/placed_feature/house.json.
