/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.gatekeeper

import javax.inject.Inject

class RunGatekeeperCheckUseCase
    @Inject
    constructor(
        private val repository: GatekeeperRepository,
    ) {
        suspend operator fun invoke(): GatekeeperResult = repository.checkAccess()
    }
