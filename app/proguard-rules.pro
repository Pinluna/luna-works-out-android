# Keep osmdroid's reflection on tile sources and the app model names stable
# enough for debugging builds; release has shrinking disabled, so this is only
# future-proofing.
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**
