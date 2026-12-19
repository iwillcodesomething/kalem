package io.github.iwillcodesomething.kalem

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.iwillcodesomething.kalem.arayuz.KalemModel
import io.github.iwillcodesomething.kalem.arayuz.KalemUygulamasi

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val model: KalemModel = viewModel()
            KalemUygulamasi(model)
        }
    }
}
