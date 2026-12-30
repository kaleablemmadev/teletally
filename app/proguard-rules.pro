# Room generates Database_Impl classes and loads them by reflection.
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class **.*_Impl { *; }

# Keep DAO method signatures so Room's generated code matches at runtime.
-keepclassmembers class * implements androidx.room.Dao {
    public <methods>;
}