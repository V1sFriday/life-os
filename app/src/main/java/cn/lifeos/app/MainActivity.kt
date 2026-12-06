package cn.lifeos.app
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.*
import android.content.Intent
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: LifeViewModel by viewModels()
    private var requestedPage by mutableIntStateOf(-1)
    private var requestedTodo by mutableStateOf<String?>(null)
    private var startupAllowed by mutableStateOf(false)
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_Life)
        super.onCreate(savedInstanceState)
        if(android.os.Build.VERSION.SDK_INT>=31) {
            val content=findViewById<android.view.View>(android.R.id.content)
            content.viewTreeObserver.addOnPreDrawListener(object: android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if(!model.state.loaded) return false
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
            })
            splashScreen.setOnExitAnimationListener { splash ->
                if(android.animation.ValueAnimator.areAnimatorsEnabled())
                    splash.animate().alpha(0f).setDuration(160).withEndAction {splash.remove()}.start()
                else splash.remove()
            }
        }
        enableEdgeToEdge()
        if(savedInstanceState==null) handleIntent(intent)
        startupAllowed=(application as LifeApp).startupGate.claim(savedInstanceState!=null,requestedPage>=0)
        setContent { LifeTheme { LifeScreen(model,requestedPage,requestedTodo,startupAllowed) { requestedTodo = null } } }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); startupAllowed=false; handleIntent(intent) }
    override fun onResume() {
        super.onResume()
        (application as LifeApp).scope.launch { Alarms.rebuild(this@MainActivity) }
        model.updates.foreground()
    }
    private fun handleIntent(value: Intent) {
        requestedPage = value.getIntExtra("page",-1)
        requestedTodo = value.getStringExtra("todo")
    }
    override fun onStop() {
        startupAllowed=false
        super.onStop()
        (application as LifeApp).scope.launch { model.repo.checkpoint() }
    }
}
