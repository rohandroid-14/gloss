package io.github.rohandroid14.gloss

import io.github.rohandroid14.gloss.domain.ipaToRespelling
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PronunciationTest {
    @Test
    fun convertsDottedIpaWithSShift() {
        assertEquals("NAW-struhm", ipaToRespelling("/ˈnɒs.tɹəm/"))
        assertEquals("NAW-struhm", ipaToRespelling("[ˈnɒs.tɹəm]"))
    }

    @Test
    fun convertsCommonVocabularyWords() {
        assertEquals("dihl-ih-TAN-tee", ipaToRespelling("/ˌdɪl.ɪˈtæn.ti/"))
        assertEquals("luh-KAWN-ihk", ipaToRespelling("/ləˈkɒn.ɪk/"))
        assertEquals("ih-FEHM-uh-ruhl", ipaToRespelling("/ɪˈfɛm.ə.ɹəl/"))
        assertEquals("PEHT-rih-kawr", ipaToRespelling("/ˈpɛt.ɹɪ.kɔːr/"))
    }

    @Test
    fun convertsMultiWordAndUndottedIpa() {
        assertEquals("KIHK dhuh BUH-kiht", ipaToRespelling("/ˈkɪk ðə ˈbʌkɪt/"))
        assertEquals("luh-KAW-nihk", ipaToRespelling("/ləˈkɒnɪk/"))
        assertEquals("NAW-struhm", ipaToRespelling("/ˈnɒstɹəm/"))
    }

    @Test
    fun handlesAffricatesSyllabicConsonantsAndTieBars() {
        assertEquals("CHAYNJ", ipaToRespelling("/ˈt͡ʃeɪnd͡ʒ/"))
        assertEquals("juhj", ipaToRespelling("/ˌdʒʌdʒ/"))
        assertEquals("BAWT-uhl", ipaToRespelling("/ˈbɒt.l̩/"))
        assertEquals("BUHT-uhn", ipaToRespelling("/ˈbʌt.n̩/"))
        assertEquals("THUR-oh", ipaToRespelling("/ˈθɜː.əʊ/"))
    }

    @Test
    fun handlesDarkLAndMixedCaseIpa() {
        assertEquals("KUUL", ipaToRespelling("/ˈkʊɫ/"))
        assertEquals("NAW-struhm", ipaToRespelling("/ˈNɒs.tɹəm/"))
        assertEquals("CHAYNJ", ipaToRespelling("/ˈt\u035Cʃeɪnd\u035Cʒ/"))
    }

    @Test
    fun returnsNullForBlankOrNonPhoneticInput() {
        assertNull(ipaToRespelling(""))
        assertNull(ipaToRespelling("   "))
        assertNull(ipaToRespelling("//"))
        assertNull(ipaToRespelling("[]"))
        assertNull(ipaToRespelling("/ˈ/"))
        assertNull(ipaToRespelling("/ʔ/"))
        assertNull(ipaToRespelling("/---/"))
        assertNull(ipaToRespelling("/12345/"))
        assertNull(ipaToRespelling("123"))
    }
}
