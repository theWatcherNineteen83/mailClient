package de.metis.mail.storage;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * F-FTS5: MATCH-Ausdruck-Bau und FullText-Markierung im SearchQueryBuilder.
 * Sicherheitsziel: kein Nutzertext kann die FTS5-Syntax verlassen.
 */
class SearchQueryBuilderFtsTest {

    private final SearchQueryBuilder builder = new SearchQueryBuilder();

    @Test
    void plainQueryIsMarkedFullText() {
        assertTrue(builder.build("rechnung").fullText());
        assertTrue(builder.build("urlaub fotos").fullText());
    }

    @Test
    void fieldPrefixQueriesAreNotFullText() {
        assertFalse(builder.build("from:alice").fullText());
        assertFalse(builder.build("subject:Test").fullText());
        assertFalse(builder.build("has:attachment:true").fullText());
        assertFalse(builder.build("").fullText());
        assertFalse(builder.build(null).fullText());
    }

    @Test
    void prefixWithoutValueStaysNeutral() {
        // "from:" ohne Wert -> leerer Rest bleibt neutral (bestehendes Verhalten)
        assertFalse(builder.build("from:").fullText());
        assertFalse(builder.build("subject:urlaub").fullText());
    }

    @Test
    void singleTokenBecomesQuotedPrefixPhrase() {
        assertEquals("\"rechnung\"*", SearchQueryBuilder.ftsMatch("rechnung"));
    }

    @Test
    void multipleTokensAreAndJoined() {
        assertEquals("\"urlaub\"* AND \"fotos\"*", SearchQueryBuilder.ftsMatch("  urlaub   fotos "));
    }

    @Test
    void quotesInUserTextCannotBreakFtsSyntax() {
        // Anfuehrungszeichen werden entfernt statt escaped — kein Syntax-Ausbruch moeglich.
        assertEquals("\"OR\"* AND \"1=1\"*", SearchQueryBuilder.ftsMatch("\" OR \"1=1"));
        String m = SearchQueryBuilder.ftsMatch("a\"b");
        assertEquals("\"ab\"*", m);
    }

    @Test
    void ftsSpecialCharsStayInsideQuotedPhrase() {
        // '*', ':', '^', '-' sind innerhalb einer gequoteten Phrase harmlos.
        assertEquals("\"a*b\"*", SearchQueryBuilder.ftsMatch("a*b"));
        assertEquals("\"from:x\"*", SearchQueryBuilder.ftsMatch("from:x"));
        assertEquals("\"-x\"*", SearchQueryBuilder.ftsMatch("-x"));
    }

    @Test
    void emptyOrQuoteOnlyInputYieldsNull() {
        assertNull(SearchQueryBuilder.ftsMatch(null));
        assertNull(SearchQueryBuilder.ftsMatch(""));
        assertNull(SearchQueryBuilder.ftsMatch("   "));
        assertNull(SearchQueryBuilder.ftsMatch("\"\""));
    }
}
