/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.about

/**
 * Single source of truth for the identity this fork is published under.
 *
 * Rename the GitHub account and only this file has to change: the About screen,
 * the app-icon credit badge and the contributors list all read from here.
 */
object Owner {
    /** Display name shown on About and under community app icons. */
    const val Name = "ΛLΞX JΛMΞS ᗪEV"

    /** GitHub profile. */
    const val ProfileUrl = "https://github.com/AlexJamesHQ"

    /** GitHub account name (the part after github.com/). */
    const val UserName = "AlexJamesHQ"

    /** The one repository this build ships from and checks for updates. */
    const val RepositoryUrl = "https://github.com/AlexJamesHQ/Apple-Music"

    /** "owner/repo", for GitHub API paths. */
    const val RepositorySlug = "AlexJamesHQ/Apple-Music"

    /** Avatar used on the About lead-developer card. */
    const val AvatarUrl = "https://avatars.githubusercontent.com/u/169815417?v=4"
}
