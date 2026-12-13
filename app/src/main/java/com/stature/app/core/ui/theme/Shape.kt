package com.stature.app.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

// ── Shape tokens (§5 design-system.md) ───────────────────────────────────────
// shapeXs (4 dp)  → extraSmall : indikator kecil
// shapeSm (8 dp)  → small      : text field, chip persegi
// shapeMd (12 dp) → medium     : tombol, kartu
// shapeLg (16 dp) → large      : kartu hasil, banner
// shapeXl (24 dp) → extraLarge : sisi atas bottom sheet
// shapeFull       : badge, chip status, avatar, FAB — gunakan CircleShape atau 50% radius

val StatureShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)
