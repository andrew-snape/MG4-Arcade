pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "MG4-Arcade"
include(":app")
// Stand-in for the car's vehicle service. For the Mac emulator only, never the car.
include(":fakecar")
