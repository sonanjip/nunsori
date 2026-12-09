package com.lsa.app.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class EmbeddingKeyTest {
    @Test fun firstVersionKeepsTheId() {
        assertEquals("eg2-740m", embeddingKey("eg2-740m", 1))
        assertEquals("eg2-740m", embeddingKey("eg2-740m", 0))
    }

    @Test fun otherVersionsAreAnotherKey() {
        assertEquals("eg2-740m#v1001", embeddingKey("eg2-740m", 1001))
        assertNotEquals(embeddingKey("eg2-740m", 1), embeddingKey("eg2-740m", 2))
    }
}
