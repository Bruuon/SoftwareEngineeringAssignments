package elm.agent;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FixedSizeRuleChunkerTest {

    @Test
    void slicesPlainTextMechanicallyByFixedCharacterLengthWithoutOverlap() {
        String text = "起送价只看商品小计，配送费不计入起送金额。同一笔订单最多使用一张红包，能否使用以结算校验为准。";
        var chunks = new FixedSizeRuleChunker(20).chunk(text);

        assertEquals(3, chunks.size());
        assertEquals("rule:chunk-1", chunks.get(0).id());
        assertEquals(20, chunks.get(0).content().length());
        assertEquals("rule:chunk-2", chunks.get(1).id());
        assertEquals(20, chunks.get(1).content().length());
        assertEquals("rule:chunk-3", chunks.get(2).id());
        assertEquals(text, chunks.get(0).content() + chunks.get(1).content() + chunks.get(2).content());
    }

    @Test
    void loadsRawPlatformRulesResourceIntoFixedSizeChunks() {
        var chunks = new FixedSizeRuleChunker().chunkResource("knowledge/platform-rules-raw.txt");
        assertTrue(chunks.size() >= 8);
        assertEquals("rule:chunk-1", chunks.get(0).id());
        assertTrue(chunks.get(0).content().length() <= FixedSizeRuleChunker.DEFAULT_CHUNK_SIZE);
    }
}
