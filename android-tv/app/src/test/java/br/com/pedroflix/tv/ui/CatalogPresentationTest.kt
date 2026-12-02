package br.com.pedroflix.tv.ui

import br.com.pedroflix.tv.domain.model.ContentType
import br.com.pedroflix.tv.domain.model.MediaContent
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogPresentationTest {
    @Test fun `removes only repeated provider section prefixes`() {
        assertEquals("Filmes | 4K", conventionalRailTitle("Filmes", "Filmes | 4K"))
        assertEquals("Filmes | Documentários", conventionalRailTitle("Filmes", "Filme: Documentários"))
        assertEquals("Filmes | CINEMA", conventionalRailTitle("Filmes", "MOVIES / CINEMA"))
        assertEquals("Filmes | 4K", conventionalRailTitle("Filmes", "Filmes | Filmes | 4K"))
        assertEquals("Séries | Drama", conventionalRailTitle("Séries", "Series — Drama"))
        assertEquals("Séries | Comédia", conventionalRailTitle("Séries", "Seriados - Comédia"))
        assertEquals("TV | Esportes", conventionalRailTitle("TV", "TV ao vivo / Esportes"))
        assertEquals("TV | Notícias", conventionalRailTitle("TV", "LIVE TV: Notícias"))
        assertEquals("Filmes", conventionalRailTitle("Filmes", "VOD"))
        assertEquals("Séries | Suspense", conventionalRailTitle("Séries", "TV SERIES | Suspense"))
        assertEquals("Séries | Infantil", conventionalRailTitle("Séries", "SHOW / Infantil"))
        assertEquals("TV | Aberta", conventionalRailTitle("TV", "Televisão - Aberta"))
    }

    @Test fun `recognizes every supported provider delimiter`() {
        val categories = listOf(
            "Filmes|4K",
            "Filmes:4K",
            "Filmes/4K",
            "Filmes-4K",
            "Filmes–4K",
            "Filmes—4K"
        )

        categories.forEach { category ->
            assertEquals(category, "Filmes | 4K", conventionalRailTitle("Filmes", category))
        }
    }

    @Test fun `preserves legitimate category names and casing`() {
        assertEquals("Filmes | Filmes clássicos", conventionalRailTitle("Filmes", "Filmes clássicos"))
        assertEquals("Filmes | CINEMA", conventionalRailTitle("Filmes", "CINEMA"))
        assertEquals("Filmes", conventionalRailTitle("Filmes", "Filmes"))
        assertEquals("Filmes | Sci-Fi", conventionalRailTitle("Filmes", "Sci-Fi"))
        assertEquals("Filmes | Ação/Aventura", conventionalRailTitle("Filmes", "Ação/Aventura"))
        assertEquals("Filmes | Cinema: Clássicos", conventionalRailTitle("Filmes", "Cinema: Clássicos"))
        assertEquals(
            "Filmes | Ficção científica - Aventura",
            conventionalRailTitle("Filmes", "Filmes - Ficção científica - Aventura")
        )
    }

    @Test fun `uses a stable uncategorized label for empty provider values`() {
        assertEquals("Filmes | Sem categoria", conventionalRailTitle("Filmes", ""))
        assertEquals("Filmes | Sem categoria", conventionalRailTitle("Filmes", "   "))
        assertEquals("Filmes | Sem categoria", conventionalRailTitle("Filmes", "Sem categoria"))
    }

    @Test fun `merges equivalent rails and removes only repeated logical items`() {
        val first = media("1", "4K")
        val second = media("2", "Filmes | 4k")
        val third = media("3", "FILMES: 4K")
        val duplicateFirst = first.copy(category = "Filmes / 4K")
        val sameProviderIdFromAnotherSource = first.copy(sourceId = 2, category = "MOVIES - 4K")
        val sameProviderIdWithAnotherType = first.copy(type = ContentType.SERIES, category = "VOD | 4K")

        val rail = conventionalRails(
            "Filmes",
            listOf(first, second, duplicateFirst, third, sameProviderIdFromAnotherSource, sameProviderIdWithAnotherType)
        ).single()

        assertEquals("Filmes | 4K", rail.title)
        assertEquals(
            listOf(
                Triple(1L, ContentType.MOVIE, "1"),
                Triple(1L, ContentType.MOVIE, "2"),
                Triple(1L, ContentType.MOVIE, "3"),
                Triple(2L, ContentType.MOVIE, "1"),
                Triple(1L, ContentType.SERIES, "1")
            ),
            rail.items.map { Triple(it.sourceId, it.type, it.id) }
        )
    }

    @Test fun `merges empty and explicit uncategorized groups`() {
        val rails = conventionalRails("Filmes", listOf(media("1", ""), media("2", "Sem categoria")))

        assertEquals(1, rails.size)
        assertEquals("Filmes | Sem categoria", rails.single().title)
        assertEquals(listOf("1", "2"), rails.single().items.map { it.id })
    }

    private fun media(id: String, category: String) = MediaContent(
        id = id,
        sourceId = 1,
        type = ContentType.MOVIE,
        title = "Filme $id",
        streamUrl = "http://example.test/$id.mp4",
        category = category
    )
}
