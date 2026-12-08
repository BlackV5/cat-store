package com.blackv5.catstore

/**
 * Where Cat Store itself is published. These two values are the only place to edit when the
 * project moves to your own GitHub account: the About screen uses them for the self-update check
 * and for the project link, and `.github/workflows/release.yml` publishes releases there.
 */
object CatStoreInfo {
    const val REPO_OWNER = "BlackV5"
    const val REPO_NAME = "cat-store"
    const val PROJECT_URL = "https://github.com/$REPO_OWNER/$REPO_NAME"
    const val REPO_LABEL = "$REPO_OWNER/$REPO_NAME"
}
