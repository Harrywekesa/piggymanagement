package com.phms.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController

data class MoreModuleItem(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val iconTint: Color,
    val iconBg: Color
)

@Composable
fun MoreScreen(navController: NavController) {
    val modules = listOf(
        MoreModuleItem(
            route = "health",
            title = "Health & Vet",
            subtitle = "Vaccines, diseases, meds & withdrawal",
            icon = Icons.Default.LocalHospital,
            iconTint = Color(0xFFE57373),
            iconBg = Color(0xFF3E1A1A)
        ),
        MoreModuleItem(
            route = "breeding",
            title = "Breeding & Gestation",
            subtitle = "Sow mating, gestation & farrowing",
            icon = Icons.Default.Favorite,
            iconTint = Color(0xFFF06292),
            iconBg = Color(0xFF3E1A2B)
        ),
        MoreModuleItem(
            route = "market",
            title = "Market & Sales",
            subtitle = "Pig sales & Kenya buyers directory",
            icon = Icons.Default.ShoppingCart,
            iconTint = Color(0xFFFFB74D),
            iconBg = Color(0xFF3E2D1A)
        ),
        MoreModuleItem(
            route = "reports",
            title = "Reports & Analytics",
            subtitle = "Financial P&L, feed usage & herd census",
            icon = Icons.Default.BarChart,
            iconTint = Color(0xFF64B5F6),
            iconBg = Color(0xFF1A2B3E)
        ),
        MoreModuleItem(
            route = "settings",
            title = "Farm Settings",
            subtitle = "Farm profile, backup, restore & demo",
            icon = Icons.Default.Settings,
            iconTint = Color(0xFF81C784),
            iconBg = Color(0xFF1A3E22)
        ),
        MoreModuleItem(
            route = "help_center",
            title = "Farm Guide",
            subtitle = "Tour, FAQs, feeding & mix guide",
            icon = Icons.Default.School,
            iconTint = Color(0xFF81C784),
            iconBg = Color(0xFF1B3A1B)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = "Farm Management Modules",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Text(
            text = "Select a module to manage your herd operations",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .clickable { navController.navigate("expenses") },
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, Color(0xFF4CAF50))
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1A3E22)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = null,
                        tint = Color(0xFF81C784),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Expenses & Financial Ledger",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Record expenses & inspect pig purchases, feed, medication & net P&L",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp
                    )
                }
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF81C784))
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            modules.chunked(2).forEach { rowModules ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowModules.forEach { module ->
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 136.dp)
                                .clickable { navController.navigate(module.route) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(module.iconBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = module.icon,
                                        contentDescription = null,
                                        tint = module.iconTint,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = module.title,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = module.subtitle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        minLines = 2,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    if (rowModules.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
