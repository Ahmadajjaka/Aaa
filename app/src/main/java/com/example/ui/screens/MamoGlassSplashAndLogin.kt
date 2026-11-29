package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.data.local.entity.UserEntity
import com.example.domain.model.DigitStyle
import com.example.domain.model.UserRole
import com.example.ui.components.BiometricAuthHelper
import com.google.firebase.auth.FirebaseUser
import kotlin.math.PI

// ─────────────────────────────────────────────────────────────────────────────
// 1) الألوان والمنحنيات لواجهة الترحيب والدخول النهارية (خردوات المامو)
// ─────────────────────────────────────────────────────────────────────────────

object MamoGlassColors {
    val Orange = Color(0xFFF57C00)
    val OrangeDark = Color(0xFFD95F00)
    val Navy = Color(0xFF0F2D4A)
    val CanvasDaylight = Color(0xFFF7F8FA)
    val Ink = Color(0xFF1A2B3C)
    val Border = Color(0xFFCFD8E0)
    val Hint = Color(0xFF64748B)
}

private object MamoEase {
    val OutCubic: Easing = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)
    val OutBack: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
}

private fun seg(p: Float, a: Float, b: Float, easing: Easing = LinearEasing): Float =
    easing.transform(((p - a) / (b - a)).coerceIn(0f, 1f))

private fun Color.a(alpha: Float) = copy(alpha = alpha.coerceIn(0f, 1f))

/** شعار الترس المتحرك المصغّر لشريط تحميل السبلاش */
@Composable
fun GearMark(
    assemble: Float,
    ring: Float,
    letter: Float,
    modifier: Modifier = Modifier,
    color: Color = Color.White
) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val w = size.width
        val c = center
        val teeth = 8
        val toothW = w * 0.15f
        val toothH = w * 0.17f
        val teethRadius = w * 0.40f

        for (i in 0 until teeth) {
            val p = ((assemble - i * 0.05f) / 0.65f).coerceIn(0f, 1f)
            if (p == 0f) continue
            val e = MamoEase.OutBack.transform(p)
            val dist = (1f - e) * w * 1.2f
            val spinDeg = (1f - e) * (if (i % 2 == 0) 1.6f else -1.6f) * (180f / PI.toFloat())

            rotate(degrees = i * (360f / teeth) + spinDeg, pivot = c) {
                drawRoundRect(
                    color = color.a(p),
                    topLeft = Offset(c.x - toothW / 2, c.y - (teethRadius + dist) - toothH / 2),
                    size = Size(toothW, toothH),
                    cornerRadius = CornerRadius(toothW * 0.28f)
                )
            }
        }

        if (ring > 0f) {
            val r = w * 0.24f
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * ring,
                useCenter = false,
                topLeft = Offset(c.x - r, c.y - r),
                size = Size(r * 2, r * 2),
                style = Stroke(width = w * 0.12f, cap = StrokeCap.Round)
            )
        }

        if (letter > 0f) {
            val layout = measurer.measure(
                text = "م",
                style = TextStyle(
                    color = color.a(letter),
                    fontSize = (w * 0.26f).toSp(),
                    fontWeight = FontWeight.Black
                )
            )
            val s = 0.6f + 0.4f * MamoEase.OutBack.transform(letter.coerceIn(0f, 1f))
            scale(scale = s, pivot = c) {
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height / 2f)
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 2) شاشة السبلاش الحركية بخلفية الورشة الواقعية المخصصة
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun MamoGlassSplashScreen(
    onFinished: () -> Unit
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 2600, easing = LinearEasing))
        onFinished()
    }

    val p = progress.value
    val fadeIn = seg(p, 0.0f, 0.25f, MamoEase.OutCubic)
    val bgScale = 1.07f - 0.07f * seg(p, 0.0f, 0.90f, MamoEase.OutCubic)
    val exitAlpha = 1f - seg(p, 0.88f, 1.0f, MamoEase.OutCubic)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F2D4A))
    ) {
        Image(
            painter = painterResource(id = R.drawable.bg_splash_workshop),
            contentDescription = "خلفية متجر خردوات المامو",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = fadeIn * exitAlpha
                    scaleX = bgScale
                    scaleY = bgScale
                }
        )

        // تدرج لطيف بالأسفل لوضوح شريط التحميل
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(180.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0x880B1C2E))
                    )
                )
        )

        Surface(
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.92f),
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 36.dp)
                .graphicsLayer {
                    alpha = fadeIn * exitAlpha
                    translationY = 18f * density * (1f - fadeIn)
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                GearMark(
                    assemble = seg(p, 0.0f, 0.45f),
                    ring = seg(p, 0.15f, 0.6f),
                    letter = seg(p, 0.35f, 0.7f),
                    color = MamoGlassColors.Orange,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.width(150.dp)) {
                    Text(
                        text = "جاري تجهيز المتجر...",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MamoGlassColors.Navy
                    )
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { p.coerceIn(0f, 1f) },
                        color = MamoGlassColors.Orange,
                        trackColor = Color(0xFFE2E8F0),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 3) شاشة تسجيل الدخول النهارية بدون حقل رقم الجوال + خلفية الورشة العلوية
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun Stagger(t: Float, a: Float, b: Float, content: @Composable () -> Unit) {
    val v = seg(t, a, b, MamoEase.OutCubic)
    Box(
        Modifier.graphicsLayer {
            alpha = v
            translationY = 18f * density * (1f - v)
        }
    ) { content() }
}

@Composable
fun MamoGlassLoginScreen(
    hasAdmin: Boolean,
    users: List<UserEntity>,
    firebaseUser: FirebaseUser?,
    digitStyle: DigitStyle,
    storePhone: String,
    isBusy: Boolean,
    errorMessage: String?,
    onToggleDigitStyle: () -> Unit,
    onPinLogin: (userId: String, pin: String) -> Unit,
    onBiometricUnlock: () -> Unit,
    onGoogleSignInClick: () -> Unit,
    onOpenFirstRunSetup: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(900, easing = LinearEasing)) }
    val t = enter.value

    var selectedUserId by remember(users) { mutableStateOf(users.firstOrNull()?.id ?: "") }
    val selectedUser = remember(users, selectedUserId) {
        users.firstOrNull { it.id == selectedUserId } ?: users.firstOrNull()
    }
    var password by rememberSaveable { mutableStateOf("") }
    var obscure by rememberSaveable { mutableStateOf(true) }
    var passError by remember { mutableStateOf<String?>(null) }
    var showForgotDialog by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    var showAdminCreateInfoDialog by remember { mutableStateOf(false) }

    val showBiometric = hasAdmin &&
        selectedUser?.role == UserRole.ADMIN.name &&
        selectedUser.biometricEnabled &&
        activity != null &&
        BiometricAuthHelper.canUseBiometric(activity)

    fun submit() {
        if (!hasAdmin) {
            onOpenFirstRunSetup()
            return
        }
        passError = if (password.length < 4) "أدخل رمز PIN أو كلمة المرور (4 أرقام على الأقل)" else null
        if (passError != null) return
        selectedUser?.let { onPinLogin(it.id, password) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MamoGlassColors.CanvasDaylight)
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // الرأس العلوي المنحني بصورة الورشة وشعار خردوات المامو
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(235.dp)
                    .clip(RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.bg_login_workshop_header),
                    contentDescription = "واجهة متجر خردوات المامو",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // زر تبديل نمط الأرقام
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White.copy(alpha = 0.88f),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(14.dp)
                        .clickable(onClick = onToggleDigitStyle)
                        .testTag("glass_login_locale_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (digitStyle == DigitStyle.ENGLISH) "123" else "١٢٣",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = MamoGlassColors.Navy
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Filled.Language,
                            contentDescription = "تبديل نمط الأرقام",
                            tint = MamoGlassColors.Navy,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // محتوى تسجيل الدخول النهاري (بدون حقل رقم الجوال)
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Stagger(t, 0.05f, 0.45f) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "مرحبًا بعودتك",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            color = MamoGlassColors.Navy,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (hasAdmin) "سجّل للدخول للمتابعة" else "قم بإعداد حساب المدير لبدء العمل",
                            fontSize = 15.sp,
                            color = MamoGlassColors.Hint,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (hasAdmin && users.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Stagger(t, 0.12f, 0.55f) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                        ) {
                            users.forEach { user ->
                                val isSel = user.id == selectedUser?.id
                                val isAdmin = user.role == UserRole.ADMIN.name
                                FilterChip(
                                    selected = isSel,
                                    onClick = {
                                        selectedUserId = user.id
                                        password = ""
                                    },
                                    label = { Text(user.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isAdmin) Icons.Filled.AdminPanelSettings else Icons.Filled.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MamoGlassColors.Orange.a(0.14f),
                                        selectedLabelColor = MamoGlassColors.OrangeDark,
                                        selectedLeadingIconColor = MamoGlassColors.OrangeDark
                                    ),
                                    modifier = Modifier.testTag("user_select_${user.id}")
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // حقل كلمة المرور / رمز PIN فقط (تم إلغاء حقل رقم الجوال بناءً على طلب المستخدم)
                Stagger(t, 0.20f, 0.65f) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            passError = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("glass_login_pin_input"),
                        placeholder = {
                            Text(
                                if (hasAdmin) "كلمة المرور / رمز PIN" else "اضغط تسجيل الدخول لإعداد حساب المدير",
                                color = MamoGlassColors.Hint
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = MamoGlassColors.Navy)
                        },
                        trailingIcon = {
                            IconButton(onClick = { obscure = !obscure }) {
                                Icon(
                                    if (obscure) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "إظهار/إخفاء الرمز",
                                    tint = MamoGlassColors.Hint
                                )
                            }
                        },
                        visualTransformation = if (obscure) PasswordVisualTransformation() else VisualTransformation.None,
                        singleLine = true,
                        isError = passError != null,
                        supportingText = passError?.let { { Text(it) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(14.dp),
                        colors = glassFieldColors()
                    )
                }

                Stagger(t, 0.28f, 0.72f) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "‹ نسيت كلمة المرور؟",
                            color = MamoGlassColors.Navy,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clickable { showForgotDialog = true }
                                .padding(vertical = 6.dp)
                        )
                        if (showBiometric && activity != null) {
                            TextButton(
                                onClick = {
                                    BiometricAuthHelper.authenticate(
                                        activity = activity,
                                        onSuccess = onBiometricUnlock,
                                        onError = {}
                                    )
                                },
                                modifier = Modifier.testTag("biometric_login_button")
                            ) {
                                Icon(Icons.Filled.Fingerprint, contentDescription = "البصمة", tint = MamoGlassColors.OrangeDark)
                                Spacer(Modifier.width(4.dp))
                                Text("فتح بالبصمة", color = MamoGlassColors.OrangeDark, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))

                // زر تسجيل الدخول البرتقالي البارز
                Stagger(t, 0.35f, 0.80f) {
                    Button(
                        onClick = { submit() },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("pin_submit_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MamoGlassColors.Orange,
                            contentColor = Color.White,
                            disabledContainerColor = MamoGlassColors.Orange.a(0.6f),
                            disabledContentColor = Color.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Text(
                                text = if (hasAdmin) "تسجيل الدخول" else "إعداد حساب المدير الآن",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // زر إنشاء حساب جديد المحدد بالأزرق الكحلي
                Stagger(t, 0.42f, 0.86f) {
                    OutlinedButton(
                        onClick = {
                            if (!hasAdmin) {
                                onOpenFirstRunSetup()
                            } else {
                                showAdminCreateInfoDialog = true
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("glass_login_secondary_btn"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, MamoGlassColors.Navy),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.White,
                            contentColor = MamoGlassColors.Navy
                        )
                    ) {
                        Text(
                            text = "إنشاء حساب جديد",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Stagger(t, 0.48f, 0.92f) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).height(1.dp).background(MamoGlassColors.Border))
                        Text(
                            text = "أو",
                            color = MamoGlassColors.Hint,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                        Box(Modifier.weight(1f).height(1.dp).background(MamoGlassColors.Border))
                    }
                }

                Spacer(Modifier.height(16.dp))

                // زر تسجيل الدخول باستخدام Google
                Stagger(t, 0.54f, 1.0f) {
                    OutlinedButton(
                        onClick = onGoogleSignInClick,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("glass_login_google_btn"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MamoGlassColors.Border),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.White,
                            contentColor = MamoGlassColors.Ink
                        )
                    ) {
                        Icon(
                            imageVector = if (firebaseUser != null) Icons.Filled.CloudDone else Icons.Filled.AccountCircle,
                            contentDescription = null,
                            tint = if (firebaseUser != null) Color(0xFF2E9E5B) else Color(0xFF4285F4),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (firebaseUser != null) {
                                "مربوط: ${firebaseUser.email ?: "Google"}"
                            } else {
                                "تسجيل الدخول باستخدام Google"
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.height(72.dp))
            }
        }

        // زر الدعم الفعّال
        Surface(
            shape = CircleShape,
            color = MamoGlassColors.Navy,
            shadowElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(18.dp)
                .size(48.dp)
                .clickable { showSupportDialog = true }
                .testTag("glass_login_support_btn")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.SupportAgent, contentDescription = "الدعم والمساعدة", tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
    }

    if (showForgotDialog) {
        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            title = { Text("استعادة الدخول") },
            text = {
                Text(
                    if (showBiometric) {
                        "يعمل التطبيق محلياً بالكامل على SQLite. يمكنك فتح حساب المدير فوراً باستخدام بصمة الإصبع ثم تحديث رمز PIN من الإعدادات."
                    } else {
                        "يعمل التطبيق محلياً بالكامل على SQLite دون خادم كلمات مرور خارجي. إذا نسيت رمز عامل، يمكن للمدير إعادة تعيينه من شاشة العمال والصلاحيات."
                    }
                )
            },
            confirmButton = {
                if (showBiometric && activity != null) {
                    Button(onClick = {
                        showForgotDialog = false
                        BiometricAuthHelper.authenticate(
                            activity = activity,
                            onSuccess = onBiometricUnlock,
                            onError = {}
                        )
                    }) { Text("فتح بالبصمة") }
                } else {
                    TextButton(onClick = { showForgotDialog = false }) { Text("حسناً") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotDialog = false }) { Text("إغلاق") }
            }
        )
    }

    if (showAdminCreateInfoDialog) {
        AlertDialog(
            onDismissRequest = { showAdminCreateInfoDialog = false },
            title = { Text("إضافة حساب عامل جديد") },
            text = {
                Text("حساب المدير الرئيسي مُعدّ بالفعل على هذا الجهاز. لإضافة حساب بائع أو محاسب جديد، سجّل دخول المدير أولاً ثم انتقل إلى (المزيد ← العمال والصلاحيات).")
            },
            confirmButton = {
                TextButton(onClick = { showAdminCreateInfoDialog = false }) { Text("فهمت") }
            }
        )
    }

    if (showSupportDialog) {
        AlertDialog(
            onDismissRequest = { showSupportDialog = false },
            title = { Text("دعم متجر خردوات المامو") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("• قاعدة البيانات محلية 100% (SQLite Offline-First).")
                    Text("• النسخ السحابي المزدوج متاح بعد الدخول عبر Render (Tigris) و Google Drive.")
                    if (storePhone.isNotBlank()) {
                        Text("• هاتف المتجر المسجل: $storePhone")
                    }
                }
            },
            confirmButton = {
                if (storePhone.isNotBlank()) {
                    Button(onClick = {
                        showSupportDialog = false
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$storePhone")))
                        }
                    }) {
                        Icon(Icons.Filled.Phone, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("اتصال")
                    }
                } else {
                    TextButton(onClick = { showSupportDialog = false }) { Text("إغلاق") }
                }
            },
            dismissButton = {
                if (storePhone.isNotBlank()) {
                    TextButton(onClick = { showSupportDialog = false }) { Text("إغلاق") }
                }
            }
        )
    }
}

@Composable
private fun glassFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MamoGlassColors.Orange,
    unfocusedBorderColor = MamoGlassColors.Border,
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    errorBorderColor = Color(0xFFE05252),
    focusedTextColor = MamoGlassColors.Ink,
    unfocusedTextColor = MamoGlassColors.Ink,
    cursorColor = MamoGlassColors.Orange
)
