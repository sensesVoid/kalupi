package id.kalupi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import id.kalupi.design.KalupiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { KalupiApp() }
    }
}

@Composable
fun KalupiApp() {
    KalupiTheme { PlaceholderScreen() }
}
