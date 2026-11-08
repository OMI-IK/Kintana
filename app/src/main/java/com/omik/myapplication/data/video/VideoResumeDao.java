package com.omik.myapplication.data.video;

import androidx.annotation.Nullable;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import java.util.List;

@Dao
public interface VideoResumeDao {
    @Query("SELECT * FROM video_resume ORDER BY updated_at DESC, video_id DESC")
    List<VideoResumeEntity> getAll();

    @Nullable
    @Query("SELECT * FROM video_resume WHERE video_id = :videoId LIMIT 1")
    VideoResumeEntity find(long videoId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void put(VideoResumeEntity progress);

    @Query("DELETE FROM video_resume WHERE video_id = :videoId")
    void delete(long videoId);
}
