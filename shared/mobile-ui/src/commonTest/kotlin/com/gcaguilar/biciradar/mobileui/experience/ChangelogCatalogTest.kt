package com.gcaguilar.biciradar.mobileui.experience

import kotlin.test.Test
import kotlin.test.assertEquals

class ChangelogCatalogTest {
  @Test
  fun `latestVersionAtOrBefore reuses the newest compatible catalog entry`() {
    assertEquals("0.19.0", ChangelogCatalog.latestVersionAtOrBefore("0.19.1"))
    assertEquals("0.18.1", ChangelogCatalog.latestVersionAtOrBefore("0.18.9"))
    assertEquals("0.19.0", ChangelogCatalog.latestVersionAtOrBefore("0.20.0"))
    assertEquals("0.21.0", ChangelogCatalog.latestVersionAtOrBefore("0.21.0"))
    assertEquals("0.21.1", ChangelogCatalog.latestVersionAtOrBefore("0.22.0"))
    assertEquals("0.22.17", ChangelogCatalog.latestVersionAtOrBefore("0.22.17"))
    assertEquals("0.22.18", ChangelogCatalog.latestVersionAtOrBefore("0.22.18"))
    assertEquals("0.22.19", ChangelogCatalog.latestVersionAtOrBefore("0.22.19"))
    assertEquals("0.22.20", ChangelogCatalog.latestVersionAtOrBefore("0.22.20"))
    assertEquals("0.22.21", ChangelogCatalog.latestVersionAtOrBefore("0.22.21"))
    assertEquals("0.22.21", ChangelogCatalog.latestVersionAtOrBefore("0.22.99"))
    assertEquals("0.23.0", ChangelogCatalog.latestVersionAtOrBefore("0.23.0"))
    assertEquals("0.23.1", ChangelogCatalog.latestVersionAtOrBefore("0.23.1"))
    assertEquals("0.23.3", ChangelogCatalog.latestVersionAtOrBefore("0.23.3"))
    assertEquals("0.23.4", ChangelogCatalog.latestVersionAtOrBefore("0.23.4"))
    assertEquals("0.24.0", ChangelogCatalog.latestVersionAtOrBefore("0.24.0"))
    assertEquals("0.25.0", ChangelogCatalog.latestVersionAtOrBefore("0.25.0"))
    assertEquals("0.25.1", ChangelogCatalog.latestVersionAtOrBefore("0.25.1"))
    assertEquals("0.25.2", ChangelogCatalog.latestVersionAtOrBefore("0.25.2"))
    assertEquals("0.26.0", ChangelogCatalog.latestVersionAtOrBefore("0.26.0"))
    assertEquals("0.26.1", ChangelogCatalog.latestVersionAtOrBefore("0.26.1"))
  }

  @Test
  fun `history is sorted from newest to oldest`() {
    assertEquals(
      listOf(
        "0.26.1",
        "0.26.0",
        "0.25.2",
        "0.25.1",
        "0.25.0",
        "0.24.0",
        "0.23.4",
        "0.23.3",
        "0.23.1",
        "0.23.0",
        "0.22.21",
        "0.22.20",
        "0.22.19",
        "0.22.18",
        "0.22.17",
        "0.22.9",
        "0.22.2",
        "0.21.1",
        "0.21.0",
        "0.19.0",
        "0.18.1",
      ),
      ChangelogCatalog.history().map { it.versionName },
    )
  }
}
