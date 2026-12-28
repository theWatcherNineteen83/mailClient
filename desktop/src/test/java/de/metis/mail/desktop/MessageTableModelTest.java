package de.metis.mail.desktop;

import de.metis.mail.db.StoredMessage;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-006 (Review A6): Nach einem Reload (z. B. Gelesen-Markieren) muss die
 * Selektion ueber die Mail-ID restauriert werden koennen.
 */
class MessageTableModelTest {

    private static StoredMessage row(long id) {
        return new StoredMessage(id, 1, "<m" + id + "@x>", null, null,
                "a@x", "A", null, null, "S" + id, Instant.now(), "p", 0, null, true, false, false, null);
    }

    @Test
    void indexOfFindsRowAfterReload() {
        MessageTableModel model = new MessageTableModel();
        model.setRows(List.of(row(7), row(3), row(9)), "de");
        assertEquals(1, model.indexOf(3));
        // Reload mit neuer Reihenfolge: dieselbe Mail bleibt auffindbar.
        model.setRows(List.of(row(9), row(3), row(7)), "de");
        assertEquals(1, model.indexOf(3));
    }

    @Test
    void attachmentColumnShowsPaperclipOnlyWhenPresent() {
        StoredMessage withAtt = new StoredMessage(5, 1, "<m5@x>", null, null,
                "a@x", "A", null, null, "Mit", Instant.now(), "p", 0, null, true, false, false, null, true);
        StoredMessage without = new StoredMessage(6, 1, "<m6@x>", null, null,
                "a@x", "A", null, null, "Ohne", Instant.now(), "p", 0, null, true, false, false, null, false);
        MessageTableModel model = new MessageTableModel();
        model.setRows(List.of(withAtt, without), "de");
        assertEquals(6, model.getColumnCount());
        assertEquals("📎", model.getValueAt(0, 5));
        assertEquals("", model.getValueAt(1, 5));
    }

    @Test
    void indexOfMissingRowIsMinusOne() {
        MessageTableModel model = new MessageTableModel();
        model.setRows(List.of(row(1)), "de");
        assertEquals(-1, model.indexOf(42));
    }
}
