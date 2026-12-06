package oliveconnectBE.dto;

import java.util.Arrays;
import java.util.Objects;

public record RegistrationDocumentDownload(byte[] content, String contentType, String filename) {

    // Un record compare les tableaux par référence : on compare leur contenu (SonarQube S6218).
    @Override
    public boolean equals(Object other) {
        return other instanceof RegistrationDocumentDownload that
                && Arrays.equals(content, that.content)
                && Objects.equals(contentType, that.contentType)
                && Objects.equals(filename, that.filename);
    }

    @Override
    public int hashCode() {
        return 31 * Objects.hash(contentType, filename) + Arrays.hashCode(content);
    }

    // Jamais le contenu du document (pièce d'identité potentielle) dans les journaux : seulement sa taille.
    @Override
    public String toString() {
        return "RegistrationDocumentDownload[contentLength=" + (content == null ? 0 : content.length)
                + ", contentType=" + contentType + ", filename=" + filename + "]";
    }
}
