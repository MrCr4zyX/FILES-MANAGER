package com.example

import com.example.util.ArchiveDestinationPolicy
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ArchiveDestinationPolicyTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun normalDestinationCanBeSiblingOrNewChild() {
        val root = temp.newFolder("storage")
        val download = File(root, "Download").apply { mkdir() }
        val documents = File(root, "Documents").apply { mkdir() }
        val vault = File(root, "Android/data/app/files").apply { mkdirs() }
        val archive = File(download, "test.zip").apply { createNewFile() }
        val policy = ArchiveDestinationPolicy(archive, root, vault)
        assertEquals(download.canonicalFile, policy.destination(download, null))
        assertEquals(File(documents, "Extracted").canonicalFile, policy.destination(documents, "Extracted"))
        assertNull(policy.destination(download, "../outside"))
        assertNull(policy.destination(download, "."))
        assertNull(policy.destination(download, "a/b"))
        assertNull(policy.destination(download, "a\\b"))
        assertNull(policy.destination(download, "test.zip"))
        assertFalse(policy.canBrowse(vault))
        assertNull(policy.destination(root, null))
    }

    @Test fun vaultArchiveDoesNotEscapeVault() {
        val root = temp.newFolder("storage")
        val vault = File(root, "vault").apply { mkdir() }
        val archive = File(vault, "secret.zip").apply { createNewFile() }
        val policy = ArchiveDestinationPolicy(archive, root, vault)
        assertTrue(policy.sourceInVault)
        assertEquals(vault.canonicalFile, policy.root)
        assertFalse(policy.canBrowse(root))
        assertNull(policy.destination(root, "public"))
        assertEquals(File(vault, "secret").canonicalFile, policy.destination(vault, "secret"))
    }

    @Test fun handlesCompoundExtension() {
        assertEquals("backup", ArchiveDestinationPolicy.suggestedFolderName("backup.TAR.GZ"))
        assertEquals("Archive", ArchiveDestinationPolicy.suggestedFolderName(".zip"))
        assertEquals("backup", ArchiveDestinationPolicy.suggestedFolderName("backup.rar"))
    }
}
