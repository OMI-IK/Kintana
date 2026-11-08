package com.omik.myapplication.data.video;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Local playback progress; deliberately separate from the existing music database. */
@Entity(tableName = "video_resume")
public class VideoResumeEntity {
    @PrimaryKey
    @ColumnInfo(name = "video_id")
    public final long videoId;

    @ColumnInfo(name = "position_ms")
    public final long positionMs;

    @ColumnInfo(name = "updated_at")
    public final long updatedAt;

    public VideoResumeEntity(long videoId, long positionMs, long updatedAt) {
        this.videoId = videoId;
        this.positionMs = positionMs;
        this.updatedAt = updatedAt;
    }
}
