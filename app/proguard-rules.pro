# Room, Hilt, Glance and WorkManager ship their own consumer rules.
# Workers are instantiated by class name through WorkManager's default factory.
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
