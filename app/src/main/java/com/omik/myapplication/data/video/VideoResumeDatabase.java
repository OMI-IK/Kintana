package com.omik.myapplication.data.video;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

@Database(entities = {VideoResumeEntity.class}, version = 1, exportSchema = false)
public abstract class VideoResumeDatabase extends RoomDatabase {
    private static volatile VideoResumeDatabase instance;

    public abstract VideoResumeDao videoResumeDao();

    public static VideoResumeDatabase getInstance(Context context) {
        if (instance == null) {
            synchronized (VideoResumeDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(context.getApplicationContext(),
                            VideoResumeDatabase.class, "kintana_video_resume.db").build();
                }
            }
        }
        return instance;
    }
}
