package oliveconnectBE.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Un record compare les tableaux par référence ; ces tests fixent la comparaison par contenu (SonarQube S6218). */
class RegistrationDocumentDownloadTests {

    @Test
    void sameContentInDifferentArraysIsEqual() {
        RegistrationDocumentDownload a = new RegistrationDocumentDownload(new byte[] { 1, 2, 3 }, "application/pdf", "piece.pdf");
        RegistrationDocumentDownload b = new RegistrationDocumentDownload(new byte[] { 1, 2, 3 }, "application/pdf", "piece.pdf");

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void differentContentTypeOrNameIsNotEqual() {
        byte[] content = { 1, 2, 3 };
        RegistrationDocumentDownload base = new RegistrationDocumentDownload(content, "application/pdf", "piece.pdf");

        assertNotEquals(base, new RegistrationDocumentDownload(new byte[] { 1, 2, 4 }, "application/pdf", "piece.pdf"));
        assertNotEquals(base, new RegistrationDocumentDownload(content, "image/png", "piece.pdf"));
        assertNotEquals(base, new RegistrationDocumentDownload(content, "application/pdf", "autre.pdf"));
        assertNotEquals(base, null);
    }

    @Test
    void toStringNeverPrintsTheDocumentBytes() {
        RegistrationDocumentDownload document = new RegistrationDocumentDownload(new byte[] { 9, 8, 7, 6 }, "image/png", "cin.png");

        String text = document.toString();

        assertTrue(text.contains("contentLength=4"), text);
        assertFalse(text.contains("[B@"), text);
        assertFalse(text.contains("9, 8, 7"), text);
    }

    @Test
    void nullContentIsSupported() {
        RegistrationDocumentDownload empty = new RegistrationDocumentDownload(null, null, null);

        assertEquals(empty, new RegistrationDocumentDownload(null, null, null));
        assertTrue(empty.toString().contains("contentLength=0"));
    }
}
