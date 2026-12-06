package com.example.hellocompose.skills

import org.json.JSONObject

/**
 * A skill = local capability the AI can call via function calling.
 * Add new skills by implementing this interface and registering them.
 */
interface Skill {
    val name: String
    val description: String
    val parameters: JSONObject
    val category: String get() = "Основные"
    fun execute(args: JSONObject): String
}
