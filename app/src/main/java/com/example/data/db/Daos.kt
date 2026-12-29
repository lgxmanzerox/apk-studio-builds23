package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkflowTemplateDao {
    @Query("SELECT * FROM workflow_templates ORDER BY isDefault DESC, updatedAt DESC")
    fun observeAll(): Flow<List<WorkflowTemplateEntity>>

    @Query("SELECT * FROM workflow_templates ORDER BY isDefault DESC, updatedAt DESC")
    suspend fun getAll(): List<WorkflowTemplateEntity>

    @Query("SELECT * FROM workflow_templates WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): WorkflowTemplateEntity?

    @Query("SELECT * FROM workflow_templates WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefault(): WorkflowTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WorkflowTemplateEntity): Long

    @Query("UPDATE workflow_templates SET isDefault = 0")
    suspend fun clearDefault()

    @Query("UPDATE workflow_templates SET isDefault = 1 WHERE id = :id")
    suspend fun setDefault(id: Long)

    @Query("DELETE FROM workflow_templates WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM workflow_templates")
    suspend fun count(): Int
}

@Dao
interface RepoTemplateLinkDao {
    @Query("SELECT * FROM repo_template_links")
    fun observeAll(): Flow<List<RepoTemplateLinkEntity>>

    @Query("SELECT * FROM repo_template_links WHERE repoFullName = :repoFullName LIMIT 1")
    suspend fun getForRepo(repoFullName: String): RepoTemplateLinkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(link: RepoTemplateLinkEntity)
}

@Dao
interface UploadDao {
    @Query("SELECT * FROM upload_jobs ORDER BY createdAt DESC")
    fun observeJobs(): Flow<List<UploadJobEntity>>

    @Query("SELECT * FROM upload_jobs WHERE id = :id LIMIT 1")
    suspend fun getJob(id: String): UploadJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: UploadJobEntity)

    @Query("UPDATE upload_jobs SET status = :status, errorMessage = :error, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateJobStatus(id: String, status: String, error: String = "", updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE upload_jobs SET uploadedFiles = :uploadedFiles, uploadedBytes = :uploadedBytes, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateJobProgress(id: String, uploadedFiles: Int, uploadedBytes: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE upload_jobs SET status = 'COMPLETED', commitSha = :commitSha, uploadedFiles = totalFiles, uploadedBytes = totalBytes, errorMessage = '', updatedAt = :updatedAt WHERE id = :id")
    suspend fun markCompleted(id: String, commitSha: String, updatedAt: Long = System.currentTimeMillis())

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlobs(blobs: List<UploadBlobEntity>)

    @Query("SELECT * FROM upload_blobs WHERE jobId = :jobId")
    suspend fun getBlobs(jobId: String): List<UploadBlobEntity>

    @Query("SELECT * FROM upload_blobs WHERE jobId = :jobId AND isUploaded = 0 AND isDeleted = 0")
    suspend fun getPendingBlobs(jobId: String): List<UploadBlobEntity>

    @Query("UPDATE upload_blobs SET gitBlobSha = :sha, isUploaded = 1, errorMessage = '' WHERE jobId = :jobId AND relativePath = :path")
    suspend fun markBlobUploaded(jobId: String, path: String, sha: String)

    @Query("UPDATE upload_blobs SET errorMessage = :error WHERE jobId = :jobId AND relativePath = :path")
    suspend fun markBlobError(jobId: String, path: String, error: String)

    @Query("DELETE FROM upload_blobs WHERE jobId = :jobId")
    suspend fun deleteBlobsForJob(jobId: String)

    @Query("DELETE FROM upload_jobs WHERE id = :jobId")
    suspend fun deleteJob(jobId: String)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM download_jobs ORDER BY createdAt DESC")
    fun observeJobs(): Flow<List<DownloadJobEntity>>

    @Query("SELECT * FROM download_jobs WHERE id = :id LIMIT 1")
    suspend fun getJob(id: String): DownloadJobEntity?

    @Query("SELECT * FROM download_jobs WHERE artifactId = :artifactId AND runId = :runId LIMIT 1")
    suspend fun findByArtifact(runId: Long, artifactId: Long): DownloadJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(job: DownloadJobEntity)

    @Update
    suspend fun update(job: DownloadJobEntity)

    @Query("UPDATE download_jobs SET status = :status, errorMessage = :error, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, error: String = "", updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE download_jobs SET downloadedBytes = :downloaded, totalBytes = :total, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateProgress(id: String, downloaded: Long, total: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM download_jobs WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface KeystoreDao {
    @Query("SELECT * FROM keystore_records ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<KeystoreRecordEntity>>

    @Query("SELECT * FROM keystore_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): KeystoreRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: KeystoreRecordEntity): Long

    @Query("UPDATE keystore_records SET syncedRepoFullName = :repo WHERE id = :id")
    suspend fun markSynced(id: Long, repo: String)

    @Query("DELETE FROM keystore_records WHERE id = :id")
    suspend fun deleteById(id: Long)
}
