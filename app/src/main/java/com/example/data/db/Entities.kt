package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "workflow_templates")
data class WorkflowTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val projectType: String, // ANDROID_GRADLE, FLUTTER, WEB_TO_APK, CUSTOM
    val fileName: String = "build-apk.yml",
    val yamlContent: String,
    val isDefault: Boolean = false,
    val isBuiltIn: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "repo_template_links")
data class RepoTemplateLinkEntity(
    @PrimaryKey val repoFullName: String,
    val templateId: Long,
    val defaultBranch: String = "main",
    val lastAppName: String = "",
    val lastPackageId: String = "",
    val lastVersionName: String = "",
    val lastVersionCode: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "upload_jobs")
data class UploadJobEntity(
    @PrimaryKey val id: String,
    val repoFullName: String,
    val branch: String,
    val commitMessage: String,
    val localDirPath: String,
    val workflowFilePath: String = "",
    val totalFiles: Int,
    val uploadedFiles: Int = 0,
    val skippedFiles: Int = 0,
    val totalBytes: Long,
    val uploadedBytes: Long = 0,
    val status: String, // QUEUED, RUNNING, PAUSED, WAITING_NETWORK, COMPLETED, FAILED, CANCELLED
    val errorMessage: String = "",
    val commitSha: String = "",
    val triggerWorkflow: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "upload_blobs",
    primaryKeys = ["jobId", "relativePath"],
    indices = [Index("jobId")]
)
data class UploadBlobEntity(
    val jobId: String,
    val relativePath: String,
    val sha256: String,
    val byteSize: Long,
    val gitBlobSha: String = "",
    val isUploaded: Boolean = false,
    val isDeleted: Boolean = false,
    val errorMessage: String = ""
)

@Entity(tableName = "download_jobs")
data class DownloadJobEntity(
    @PrimaryKey val id: String,
    val repoFullName: String,
    val runId: Long,
    val artifactId: Long,
    val artifactName: String,
    val fileName: String,
    val downloadUrl: String,
    val isZipArtifact: Boolean = true,
    val totalBytes: Long = 0,
    val downloadedBytes: Long = 0,
    val localTempPath: String = "",
    val finalOutputPath: String = "",
    val extractedApkPath: String = "",
    val status: String, // QUEUED, RUNNING, PAUSED, WAITING_NETWORK, EXTRACTING, COMPLETED, FAILED, CANCELLED
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "keystore_records")
data class KeystoreRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val filePath: String,
    val alias: String,
    val storeType: String, // PKCS12 or JKS
    val encryptedStorePass: String,
    val encryptedKeyPass: String,
    val commonName: String,
    val organization: String,
    val country: String,
    val validityYears: Int,
    val sha256Fingerprint: String,
    val syncedRepoFullName: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
