package com.psk.videoplayer

import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.data.network.WebDavClient
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WebDavParserAndM3uTest {

    @Test
    fun parseMultiStatusXml_filtersSelfAndNonVideoFilesAndSortsDirectoriesFirst() {
        val sampleXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <D:multistatus xmlns:D="DAV:">
              <D:response>
                <D:href>/media/</D:href>
                <D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat>
              </D:response>
              <D:response>
                <D:href>/media/readme.txt</D:href>
                <D:propstat><D:prop><D:getcontentlength>128</D:getcontentlength><D:resourcetype/></D:prop></D:propstat>
              </D:response>
              <D:response>
                <D:href>/media/sample%20movie.mkv</D:href>
                <D:propstat><D:prop><D:getcontentlength>2048000</D:getcontentlength><D:resourcetype/></D:prop></D:propstat>
              </D:response>
              <D:response>
                <D:href>/media/Shows/</D:href>
                <D:propstat><D:prop><D:displayname>Shows</D:displayname><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat>
              </D:response>
            </D:multistatus>
        """.trimIndent()

        val entries = WebDavClient.parseMultiStatusXml(sampleXml, "https://nas.local:8443/media/")

        assertThat(entries).hasSize(2)
        assertThat(entries[0].isDirectory).isTrue()
        assertThat(entries[0].name).isEqualTo("Shows")
        assertThat(entries[0].url).isEqualTo("https://nas.local:8443/media/Shows/")

        assertThat(entries[1].isDirectory).isFalse()
        assertThat(entries[1].name).isEqualTo("sample movie.mkv")
        assertThat(entries[1].sizeBytes).isEqualTo(2048000L)
    }
}
