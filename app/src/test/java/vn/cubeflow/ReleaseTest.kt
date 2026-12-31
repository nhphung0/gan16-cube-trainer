package vn.cubeflow

import org.junit.Test
import org.junit.Assert.*

class ReleaseTest {
    @Test fun versions() {
        val versions=listOf("1.0.0","v1.0.1","1.2.0","1.10.0","2.0.0")
        versions.forEachIndexed { i,a ->
            versions.forEachIndexed { j,b -> assertEquals(i>j,newer(a,b)) }
        }
        assertFalse(newer("v1.0.0","1.0.0"))
        assertFalse(newer("2.0.0-beta","1.9.9"))
    }
    @Test fun releases() {
        val raw="""{"id":12,"tag_name":"v1.2.0","body":"Changes","assets":[
          {"name":"notes.txt","size":10,"browser_download_url":"https://github.com/x/y/notes"},
          {"name":"CubeFlow-v1.2.0.apk","size":987654,"browser_download_url":"https://github.com/x/y/releases/download/v1.2.0/CubeFlow-v1.2.0.apk"}
        ]}"""
        val r=json.decodeFromString<Release>(raw)
        assertEquals("v1.2.0",r.tag)
        assertEquals(987654L,r.apk!!.size)
        assertNull(r.copy(tag="v1.2.1").apk)
        assertNull(r.copy(assets=emptyList()).apk)
    }
}
