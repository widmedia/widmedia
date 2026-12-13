# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# JSR-305
-dontwarn javax.annotation.Nullable
-dontwarn javax.annotation.concurrent.GuardedBy

# Tink (via security-crypto) references compile-time-only Error Prone annotations
-dontwarn com.google.errorprone.annotations.**
