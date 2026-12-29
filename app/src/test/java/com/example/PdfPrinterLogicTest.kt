package com.example

import com.example.data.PageRangeParser
import com.example.data.ensurePdfExtension
import com.example.data.suggestUnlockedFileName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PdfPrinterLogicTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `page range parser handles single pages ranges and invalid inputs`() {
        assertEquals(setOf(0, 1, 2, 4), PageRangeParser.parseToZeroBased("1-3, 5", 6))
        assertEquals(setOf(1, 3, 5), PageRangeParser.parseToZeroBased("2、4、6", 6))
        assertNull(PageRangeParser.parseToZeroBased("0-2", 6))
        assertNull(PageRangeParser.parseToZeroBased("4-2", 6))
        assertNull(PageRangeParser.parseToZeroBased("1-9", 6))
        assertNull(PageRangeParser.parseToZeroBased("abc", 6))
    }

    @Test
    fun `filename helpers produce clean unlocked pdf filenames`() {
        assertEquals("statement_無密碼.pdf", suggestUnlockedFileName("statement.pdf"))
        assertEquals("bill_無密碼.pdf", suggestUnlockedFileName("bill_無密碼.PDF"))
        assertEquals("my_file.pdf", ensurePdfExtension("my/file"))
    }

    @Test
    fun `encrypted pdf requires password and saves cleanly without password`() {
        val encryptedFile = tempFolder.newFile("locked_bill.pdf")
        val unlockedFile = tempFolder.newFile("unlocked_bill.pdf")

        // Create a real AES-128 password-protected 3-page PDF
        PDDocument().use { doc ->
            repeat(3) { doc.addPage(PDPage()) }
            val accessPermission = AccessPermission().apply {
                setCanPrint(false)
                setCanExtractContent(false)
            }
            val policy = StandardProtectionPolicy("ownerSecret", "A123456789", accessPermission).apply {
                encryptionKeyLength = 128
            }
            doc.protect(policy)
            doc.save(encryptedFile)
        }

        // Opening without password must fail with InvalidPasswordException
        try {
            PDDocument.load(encryptedFile).use {
                fail("Expected InvalidPasswordException when opening encrypted PDF without password")
            }
        } catch (_: InvalidPasswordException) {
            // Expected
        }

        // Opening with wrong password must fail with InvalidPasswordException
        try {
            PDDocument.load(encryptedFile, "wrongPass").use {
                fail("Expected InvalidPasswordException for wrong password")
            }
        } catch (_: InvalidPasswordException) {
            // Expected
        }

        // Unlock with correct password, remove page 2 (keep pages 1 and 3), strip all security
        PDDocument.load(encryptedFile, "A123456789").use { doc ->
            assertTrue(doc.isEncrypted)
            assertEquals(3, doc.numberOfPages)
            doc.removePage(1)
            doc.isAllSecurityToBeRemoved = true
            doc.save(unlockedFile)
        }

        // Resulting file must open with NO password and have 2 unencrypted pages
        PDDocument.load(unlockedFile).use { cleanDoc ->
            assertFalse(cleanDoc.isEncrypted)
            assertEquals(2, cleanDoc.numberOfPages)
        }
    }
}
