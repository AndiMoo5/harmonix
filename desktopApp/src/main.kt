package de.andimoo5.harmonix

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Harmonix") {
        App()
    }
}
