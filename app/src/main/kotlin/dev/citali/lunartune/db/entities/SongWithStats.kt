/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.db.entities

import androidx.compose.runtime.Immutable

@Immutable
data class SongWithStats(
    val id: String,
    val title: String,
    val thumbnailUrl: String?,
    val songCountListened: Int,
    val timeListened: Long?,
)
