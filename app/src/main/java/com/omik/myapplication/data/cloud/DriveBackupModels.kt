package com.omik.myapplication.data.cloud

/** Metadata for an immutable KINTANA backup stored in Drive appDataFolder. */
data class DriveBackupFile(
    val id: String,
    val name: String,
    /** RFC 3339 timestamp returned by Drive. */
    val createdTime: String,
    val sizeBytes: Long?,
    val mimeType: String?
)

data class RestoredDriveBackup(
    val file: DriveBackupFile,
    val bytes: ByteArray
)

/** Maximum serialized backup size accepted for both upload and restore (10 MiB). */
const val MAX_DRIVE_BACKUP_BYTES: Int = 10 * 1024 * 1024

class DriveBackupException(
    message: String,
    cause: Throwable? = null,
    val httpStatus: Int? = null
) : Exception(message, cause)
