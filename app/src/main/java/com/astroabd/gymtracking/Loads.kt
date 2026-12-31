package com.astroabd.gymtracking

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.core.content.edit
import java.math.BigDecimal

enum class Convention(val label: String) {
    Total(""), Each("each hand"), Stack("stack"), Side("per side"), MachineTotal("total"), Single("one dumbbell")
}

data class Load(val equipment: String, val unit: String, val convention: Convention)

fun CompletedSet.measurement(): String {
    val value = "$weight $unit × $reps"
    val both = convention == Convention.Each || convention == Convention.Side
    val details = if (convention.label.isBlank()) "" else " · ${convention.label}"
    return value + details + if (both) " · ${(weight.toBigDecimal() * BigDecimal(2)).stripTrailingZeros().toPlainString()} $unit combined" else ""
}

class LoadPreferences(context: Context, private val find: (String) -> Exercise) {
    private val prefs = context.getSharedPreferences("loads", 0)
    private fun equipment(name: String) = find(name).equipment

    fun forExercise(name: String) = forExercise(find(name))

    fun forExercise(movement: Exercise): Load {
        val name = movement.name
        val equipment = movement.equipment
        val unit = prefs.getString("exercise:$name", null) ?: prefs.getString("equipment:$equipment", "kg")!!
        val convention = when (equipment) {
            "Dumbbell" -> if (movement.singleDumbbell) Convention.Single else Convention.Each
            "Machine", "Cable" -> Convention.Stack
            "Plate machine" -> if (prefs.getBoolean("side:$name", false)) Convention.Side else Convention.MachineTotal
            else -> Convention.Total
        }
        return Load(equipment, unit, convention)
    }

    fun override(name: String) = prefs.getString("exercise:$name", null)
    fun defaultUnit(equipment: String) = prefs.getString("equipment:$equipment", "kg")!!

    fun bar(unit: String) = prefs.getString("bar:$unit", if (unit == "kg") "20" else "45")!!.toBigDecimal()

    fun save(name: String, default: String, override: String?, side: Boolean, bar: String?) {
        prefs.edit {
            putString("equipment:${equipment(name)}", default)
            putString("exercise:$name", override)
            putBoolean("side:$name", side)
            if (bar != null) putString("bar:${override ?: default}", bar)
        }
    }
}

@Composable
fun LoadSettings(name: String, prefs: LoadPreferences, close: () -> Unit) {
    val load = prefs.forExercise(name)
    val equipment = load.equipment
    var default by remember { mutableStateOf(prefs.defaultUnit(equipment)) }
    var specific by remember { mutableStateOf(prefs.override(name)) }
    var side by remember { mutableStateOf(load.convention == Convention.Side) }
    val unit = specific ?: default
    var bar by remember(unit) { mutableStateOf(prefs.bar(unit).toPlainString()) }
    val valid = validatedSet(bar, "1")?.weight?.takeIf { it.toBigDecimal().signum() > 0 }
    BackHandler(onBack = close)
    Surface(shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text(name, style = MaterialTheme.typography.titleLarge)
            listOf("kg", "lb").forEach { unit ->
                FilterChip(default == unit, { default = unit }, label = { Text("$equipment in $unit") })
            }
            HorizontalDivider()
            FilterChip(specific == null, { specific = null }, label = { Text("Use equipment default") })
            listOf("kg", "lb").forEach { unit ->
                FilterChip(specific == unit, { specific = unit }, label = { Text("This exercise in $unit") })
            }
            if (equipment == "Plate machine") {
                HorizontalDivider()
                FilterChip(side, { side = true }, label = { Text("Per side") })
                FilterChip(!side, { side = false }, label = { Text("Total load") })
            }
            val isBar = equipment == "Barbell"
            if (isBar) OutlinedTextField(
                bar, { bar = it }, label = { Text("Bar weight ($unit)") }, singleLine = true,
                isError = valid == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Button({
                prefs.save(name, default, specific, side, valid.takeIf { isBar })
                close()
            }, enabled = !isBar || valid != null) { Text("Done") }
        }
    }
}
