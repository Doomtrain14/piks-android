package com.piks.android.data

import com.piks.android.data.api.ApiException
import com.piks.android.data.api.InitUploadPayload
import com.piks.android.data.api.PiksApiClient
import com.piks.android.data.api.VaultKdfParams
import com.piks.android.data.api.VaultSetupPayload
import com.piks.android.data.prefs.SettingsStore
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PiksApiClientTest {
    private lateinit var server: MockWebServer
    private lateinit var api: PiksApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("/").toString().trimEnd('/')
        api = PiksApiClient(OkHttpClient()) { baseUrl }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun loginAndListMediaParseExpectedSchema() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "user": {
                        "id": "u1",
                        "username": "alex",
                        "displayName": "Alex",
                        "role": "admin",
                        "quotaBytes": 1073741824,
                        "usedBytes": 1024,
                        "encryptByDefault": true,
                        "autoLockMinutes": 15,
                        "themePreference": "dark",
                        "accentColor": "#10B981",
                        "gridDensity": "compact",
                        "hasAvatar": true,
                        "avatarUpdatedAt": "2026-05-01T10:00:00.000Z",
                        "hasVault": true,
                        "isDisabled": false,
                        "createdAt": "2026-01-01T00:00:00.000Z"
                      }
                    }
                    """.trimIndent(),
                ),
        )

        val user = api.login("alex", "password123")
        assertEquals("alex", user.username)
        assertTrue(user.isAdmin)
        assertTrue(user.hasVault)
        assertEquals("dark", user.themePreference)
        assertEquals("#10B981", user.accentColor)
        assertEquals("compact", user.gridDensity)
        assertTrue(user.hasAvatar)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "items": [
                        {
                          "id": "m1",
                          "userId": "u1",
                          "mediaType": "photo",
                          "isEncrypted": false,
                          "filename": "sunset.jpg",
                          "mimeType": "image/jpeg",
                          "sizeBytes": 50000,
                          "takenAt": "2026-05-01T12:00:00.000Z",
                          "createdAt": "2026-05-01T12:00:00.000Z",
                          "isFavorite": true,
                          "hasThumb": true,
                          "storageStatus": "synced",
                          "uploadQuality": "storage_saver",
                          "tags": ["vacation"]
                        }
                      ],
                      "nextCursor": "2026-05-01T12:00:00.000Z|m1",
                      "totalCount": 1
                    }
                    """.trimIndent(),
                ),
        )

        val page = api.listMedia(type = "photo", favorite = true)
        assertEquals(1, page.totalCount)
        assertEquals("sunset.jpg", page.items.first().filename)
        assertEquals("storage_saver", page.items.first().uploadQuality)
        val req = server.takeRequest()
        assertEquals("/api/auth/login", req.path)
        val listReq = server.takeRequest()
        assertTrue(listReq.path!!.contains("type=photo"))
        assertTrue(listReq.path!!.contains("favorite=true"))
    }

    @Test
    fun chunkOffsetConflictExposesExpectedOffset() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(409)
                .setBody("""{"error":"Chunk offset mismatch","expectedOffset":5242880}"""),
        )

        var caught: ApiException? = null
        try {
            api.uploadChunk("up1", 0L, ByteArray(1024))
        } catch (e: ApiException) {
            caught = e
        }
        assertEquals(409, caught?.status)
        assertEquals(5242880L, caught?.expectedOffset)
    }

    @Test
    fun initUploadSerializesAndReturnsSession() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody("""{"uploadId":"up-42","chunkSize":5242880,"uploadedBytes":0,"duplicateOf":null}"""),
        )
        val res = api.initUpload(
            InitUploadPayload(
                isEncrypted = false,
                mediaType = "photo",
                filename = "cat.jpg",
                mimeType = "image/jpeg",
                totalBytes = 12345,
                originalSizeBytes = 12345,
                contentHash = "0123456789abcdef0123456789abcdef",
            ),
        )
        assertEquals("up-42", res.uploadId)
        assertEquals(5242880, res.chunkSize)
    }

    @Test
    fun setupVaultSerializesDefaultKdfParams() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody(
                    """
                    {
                      "bundle": {
                        "keyVersion": 1,
                        "kdfParams": {"algorithm":"argon2id","timeCost":3,"memoryKiB":32768,"parallelism":1},
                        "kdfSaltB64": "AAAAAAAAAAAAAAAAAAAAAA==",
                        "wrappedMasterKeyB64": "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB",
                        "wrapIvB64": "CCCCCCCCCCCCCCCC",
                        "recoveryWrappedMkB64": "DDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDD",
                        "recoveryWrapIvB64": "EEEEEEEEEEEEEEEE",
                        "updatedAt": "2026-12-08T00:00:00.000Z"
                      }
                    }
                    """.trimIndent(),
                ),
        )
        val bundle = api.setupVault(
            VaultSetupPayload(
                kdfParams = VaultKdfParams(),
                kdfSaltB64 = "AAAAAAAAAAAAAAAAAAAAAA==",
                wrappedMasterKeyB64 = "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB",
                wrapIvB64 = "CCCCCCCCCCCCCCCC",
                recoveryWrappedMkB64 = "DDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDDD",
                recoveryWrapIvB64 = "EEEEEEEEEEEEEEEE",
            ),
        )
        assertEquals(1, bundle.keyVersion)
        val reqBody = server.takeRequest().body.readUtf8()
        assertTrue(reqBody.contains("\"algorithm\":\"argon2id\""))
        assertTrue(reqBody.contains("\"timeCost\":3"))
        assertTrue(reqBody.contains("\"memoryKiB\":32768"))
        assertTrue(reqBody.contains("\"parallelism\":1"))
    }

    @Test
    fun normalizeServerUrlLowercasesSchemeAndHostForAvatarFetching() {
        assertEquals("https://piks.doomtrain.org", SettingsStore.normalizeServerUrl("Https://piks.doomtrain.org/"))
        assertEquals("http://192.168.1.5:8080", SettingsStore.normalizeServerUrl("HTTP://192.168.1.5:8080///"))
        assertEquals("https://piks.example.com/SubPath", SettingsStore.normalizeServerUrl("HTTPS://Piks.Example.COM/SubPath/"))
        assertEquals("https://piks.example.com", SettingsStore.normalizeServerUrl("Piks.Example.com"))
        assertEquals(
            "https://piks.doomtrain.org|u1",
            SettingsStore.normalizeAccountKey("Https://piks.doomtrain.org/|u1"),
        )

        val mixedCaseApi = PiksApiClient(OkHttpClient()) { "Https://Piks.Doomtrain.Org/" }
        assertEquals(
            "https://piks.doomtrain.org/api/auth/avatar/user-1?v=2026-12-13",
            mixedCaseApi.userAvatarUrl("user-1", "2026-12-13"),
        )
    }
}
