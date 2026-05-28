package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import com.example.data.AppDatabase
import com.example.data.ConversionRepository
import com.example.ui.ConverterDashboard
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.ConverterViewModel
import com.example.viewmodel.ConverterViewModelFactory

class MainActivity : ComponentActivity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    
    // Initialize Local Room Data Pipeline
    val database = AppDatabase.getDatabase(applicationContext)
    val repository = ConversionRepository(database.dao)
    
    // Create viewmodel via the factory
    val viewModelByFactory: ConverterViewModel by viewModels {
      ConverterViewModelFactory(repository)
    }

    enableEdgeToEdge()
    setContent {
      MyApplicationTheme {
        Scaffold(
          modifier = Modifier.fillMaxSize(),
          containerColor = com.example.ui.theme.SlateDarkBg
        ) { innerPadding ->
          ConverterDashboard(
            viewModel = viewModelByFactory,
            modifier = Modifier.padding(innerPadding)
          )
        }
      }
    }
  }
}
