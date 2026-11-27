# Cube Commons

An Android sandbox where four local players take turns sharing one saved board. The plane is 256 by 256 units, and every cube is 1 by 1 by 1 unit. Each cell holds one cube.

Tap an empty cell to place a cube, drag to pan, and pinch to zoom. Use Next player to switch colors and Center view to return to the origin. The board and active player are saved on the device.

Open this directory in Android Studio with Android SDK 35 and JDK 17. The project uses Gradle 8.11.1 and Android Gradle Plugin 8.9.2. With Gradle 8.11.1 installed, generate the wrapper with `gradle wrapper --gradle-version 8.11.1`, then run the app on an emulator or an Android 6.0 or newer device.
