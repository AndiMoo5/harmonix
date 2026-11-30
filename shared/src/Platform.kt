package de.andimoo5.harmonix

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
