package com.qianzong.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.qianzong.app.data.LedgerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.qianzong.app.ui.QianZongApp
class MainActivity : ComponentActivity() {
    private val ledger:LedgerViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { QianZongApp(ledger) }
        if(BuildConfig.DEBUG && intent.getBooleanExtra("skipAutoRefresh",false)) return
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                ledger.maybeRefreshAssets(onOpen=true)
                while(true) {delay(60_000);ledger.maybeRefreshAssets(onOpen=false)}
            }
        }
    }
}
