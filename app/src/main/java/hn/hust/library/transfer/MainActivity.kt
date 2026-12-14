package hn.hust.library.transfer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import hn.hust.library.transfer.config.AppContainer
import hn.hust.library.transfer.presentation.ui.screens.CreateTransferScreen
import hn.hust.library.transfer.presentation.ui.screens.LibrarianPortalScreen
import hn.hust.library.transfer.presentation.ui.screens.LoginScreen
import hn.hust.library.transfer.presentation.ui.screens.QrScannerScreen
import hn.hust.library.transfer.presentation.ui.screens.QuickAccountSwitcherDialog
import hn.hust.library.transfer.presentation.ui.screens.ResultScreen
import hn.hust.library.transfer.presentation.ui.screens.StudentMainScreen
import hn.hust.library.transfer.presentation.ui.screens.TransferDetailConfirmScreen
import hn.hust.library.transfer.presentation.ui.theme.TqbTheme
import hn.hust.library.transfer.presentation.viewmodel.AppRoute
import hn.hust.library.transfer.presentation.viewmodel.StudentTab
import hn.hust.library.transfer.presentation.viewmodel.TqbViewModel

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: TqbViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = AppContainer(applicationContext)
        // Quét các yêu cầu quá hạn khi khởi động app (ExpirationScheduler)
        container.expirationScheduler.scanAndExpireOverdue()
        viewModel = TqbViewModel(container)

        setContent {
            TqbTheme {
                TqbAppRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun TqbAppRoot(viewModel: TqbViewModel) {
    val snackbarHostState = remember { SnackbarHostState() }
    val banner = viewModel.bannerMessage

    LaunchedEffect(banner) {
        if (banner != null) {
            snackbarHostState.showSnackbar(banner)
            viewModel.dismissBanner()
        }
    }

    // Xử lý nút Back hệ thống chuẩn theo sơ đồ điều hướng Hình 4.17
    BackHandler(enabled = viewModel.route !is AppRoute.Login && viewModel.route !is AppRoute.StudentHome && viewModel.route !is AppRoute.LibrarianPortal) {
        when (viewModel.route) {
            is AppRoute.QrScanner -> viewModel.closeQrScanner()
            is AppRoute.CreateTransfer -> viewModel.cancelDraftAndReturnHome()
            is AppRoute.TransferConfirm -> {
                if (viewModel.currentPrincipal?.role == hn.hust.library.transfer.domain.model.UserRole.LIBRARIAN) {
                    viewModel.loginAsLibrarian()
                } else {
                    viewModel.navigateToStudentHome(StudentTab.TRANSFERS)
                }
            }
            is AppRoute.Result -> viewModel.navigateToStudentHome(StudentTab.LOANS)
            else -> Unit
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            when (viewModel.route) {
                AppRoute.Login -> LoginScreen(viewModel)
                AppRoute.StudentHome -> StudentMainScreen(viewModel)
                AppRoute.CreateTransfer -> CreateTransferScreen(viewModel)
                AppRoute.QrScanner -> QrScannerScreen(viewModel)
                is AppRoute.TransferConfirm -> TransferDetailConfirmScreen(viewModel)
                AppRoute.Result -> ResultScreen(viewModel)
                AppRoute.LibrarianPortal -> LibrarianPortalScreen(viewModel)
            }
        }
    }

    if (viewModel.showAccountSwitcher) {
        QuickAccountSwitcherDialog(
            viewModel = viewModel,
            onDismiss = { viewModel.showAccountSwitcher = false }
        )
    }
}
