package ke.co.coterie.plugins.model3dviewer

import org.cef.network.CefRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.nio.file.Files

class Model3DSchemeHandlerTest {

    @Test
    fun bundledViewerAssetsAreCachedAndServedWithImmutableCacheHeaders() {
        val indexBytesFirst = Model3DSchemeHandlerFactory.loadBundledViewerResource("/viewer/index.html")
        val indexBytesSecond = Model3DSchemeHandlerFactory.loadBundledViewerResource("/viewer/index.html")
        assertNotNull("Bundled /viewer/index.html must exist", indexBytesFirst)
        assertSame("Bundled resource bytes must be cached in memory", indexBytesFirst, indexBytesSecond)

        val htmlText = indexBytesFirst!!.toString(Charsets.UTF_8)
        val assetMatch = Regex("""/assets/[^"' >]+""").find(htmlText)
        assertNotNull("Expected hashed /assets/ entry in bundled index.html", assetMatch)
        val assetPath = assetMatch!!.value

        val factory = Model3DSchemeHandlerFactory()
        val indexHandler = factory.create(
            null,
            null,
            "http",
            stubRequest("http://${Model3DSchemeHandlerFactory.VIEWER_HOST}/index.html"),
        ) as Model3DResourceHandler
        assertEquals("no-cache", indexHandler.cacheControl)

        val assetHandler = factory.create(
            null,
            null,
            "http",
            stubRequest("http://${Model3DSchemeHandlerFactory.VIEWER_HOST}$assetPath"),
        ) as Model3DResourceHandler
        assertEquals("public, max-age=31536000, immutable", assetHandler.cacheControl)
    }

    @Test
    fun modelFilesUseNoCacheAndRejectTraversal() {
        val tempDir = Files.createTempDirectory("viewer-model-test")
        val model = tempDir.resolve("cube.glb")
        Files.write(model, byteArrayOf(1, 2, 3, 4))
        val token = Model3DAssetRegistry.register(model, tempDir)
        try {
            val factory = Model3DSchemeHandlerFactory()
            val modelHandler = factory.create(
                null,
                null,
                "http",
                stubRequest("http://${Model3DSchemeHandlerFactory.VIEWER_HOST}/m/$token/cube.glb"),
            ) as Model3DResourceHandler
            assertEquals("no-cache", modelHandler.cacheControl)

            val traversal = factory.create(
                null,
                null,
                "http",
                stubRequest("http://${Model3DSchemeHandlerFactory.VIEWER_HOST}/assets/../../META-INF/plugin.xml"),
            ) as Model3DResourceHandler
            val status = org.cef.misc.IntRef()
            val probe = StatusCapturingCefResponse()
            traversal.getResponseHeaders(probe, status, null)
            assertEquals(404, probe.status)
        } finally {
            Model3DAssetRegistry.unregister(token)
            Files.deleteIfExists(model)
            Files.deleteIfExists(tempDir)
        }
    }

    private fun stubRequest(url: String): CefRequest = object : CefRequest() {
        override fun dispose() {}
        override fun getIdentifier(): Long = 1L
        override fun isReadOnly(): Boolean = true
        override fun getURL(): String = url
        override fun setURL(url: String?) {}
        override fun getMethod(): String = "GET"
        override fun setMethod(method: String?) {}
        override fun setReferrer(url: String?, policy: ReferrerPolicy?) {}
        override fun getReferrerURL(): String = ""
        override fun getReferrerPolicy(): ReferrerPolicy = ReferrerPolicy.REFERRER_POLICY_DEFAULT
        override fun getPostData() = null
        override fun setPostData(postData: org.cef.network.CefPostData?) {}
        override fun getHeaderByName(name: String?): String? = null
        override fun setHeaderByName(name: String?, value: String?, overwrite: Boolean) {}
        override fun getHeaderMap(headerMap: MutableMap<String, String>?) {}
        override fun setHeaderMap(headerMap: MutableMap<String, String>?) {}
        override fun set(
            url: String?,
            method: String?,
            postData: org.cef.network.CefPostData?,
            headerMap: MutableMap<String, String>?,
        ) {}
        override fun getFlags(): Int = 0
        override fun setFlags(flags: Int) {}
        override fun getFirstPartyForCookies(): String = ""
        override fun setFirstPartyForCookies(url: String?) {}
        override fun getResourceType(): ResourceType = ResourceType.RT_SUB_RESOURCE
        override fun getTransitionType(): TransitionType = TransitionType.TT_LINK
    }

    private class StatusCapturingCefResponse : org.cef.network.CefResponse() {
        private var statusCode = 0
        private var mime = ""
        val headers = mutableMapOf<String, String>()
        override fun dispose() {}
        override fun isReadOnly(): Boolean = false
        override fun getError(): org.cef.handler.CefLoadHandler.ErrorCode =
            org.cef.handler.CefLoadHandler.ErrorCode.ERR_NONE
        override fun setError(errorCode: org.cef.handler.CefLoadHandler.ErrorCode?) {}
        override fun getStatus(): Int = statusCode
        override fun setStatus(status: Int) { statusCode = status }
        override fun getStatusText(): String = ""
        override fun setStatusText(statusText: String?) {}
        override fun getMimeType(): String = mime
        override fun setMimeType(mimeType: String?) { mime = mimeType.orEmpty() }
        override fun getHeaderByName(name: String?): String? = headers[name]
        override fun setHeaderByName(name: String?, value: String?, overwrite: Boolean) {
            if (name != null && value != null) headers[name] = value
        }
        override fun getHeaderMap(headerMap: MutableMap<String, String>?) { headerMap?.putAll(headers) }
        override fun setHeaderMap(headerMap: MutableMap<String, String>?) {}
    }
}
