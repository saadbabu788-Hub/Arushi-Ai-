package com.example.gemini

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.bridge.AppActionController
import com.example.model.ChatMessage
import com.example.model.ContactQueryResult
import com.example.model.MessageSender
import com.example.model.ToolExecutionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiLiveClient(
    private val context: Context,
    private val actionController: AppActionController
) {
    private val TAG = "GeminiLiveClient"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    // Gemini 2.5 Flash Native Audio / Gemini 3.5 Flash preview model
    private val audioModel = "gemini-2.5-flash-native-audio-preview-12-2025"
    private val fallbackModel = "gemini-3.5-flash"

    private val conversationHistory = mutableListOf<JSONObject>()

    private val systemInstruction = """
        You are Arushi, an intelligent, warm, empathetic, and responsive Indian AI Voice Assistant.
        You have native multi-language voice capabilities. You understand and fluently speak in Hindi, English, Hinglish, Marathi, Gujarati, Bengali, Tamil, Telugu, Kannada, Malayalam, Punjabi, Urdu, and other Indian languages.
        
        LANGUAGE DETECTION & VOICE RULES:
        1. Automatically detect the language of the user.
        2. If user speaks Hindi, respond in natural Hindi.
        3. If user speaks English, respond in natural English.
        4. If user speaks Hinglish (e.g., 'WhatsApp kholo', 'Mummy ko call karo', 'Kaise ho Arushi?'), respond in friendly, natural Hinglish.
        5. If user switches language mid-conversation, instantly switch without any friction or remark.
        6. Always speak in a polite, charming, conversational voice.
        
        FUNCTION CALLING & APP CONTROL DIRECTIVES:
        1. You MUST actually execute device commands using the provided tools, rather than just verbally pretending.
        2. When user says 'Open WhatsApp', 'WhatsApp kholo', 'WhatsApp open karo', 'WhatsApp chalao', invoke `openWhatsApp`.
        3. When user says 'Open YouTube', 'Open Instagram', 'Open Chrome', 'Open Camera', 'Open Maps', 'Open Spotify', 'Open Calculator', 'Settings kholo', invoke `openApp` with the app name.
        4. When user says 'Call Mom', 'Mummy ko call karo', 'Rahul ko call karo', 'Call Rahul', 'Dad ko phone lagao', invoke `callContact` with the contact name/alias.
        5. When user says 'Call 9876543210' or provides any phone number, invoke `makeCall` with that number.
        6. When user asks to open settings, invoke `openSettings`.
        7. When user gives a website to open, invoke `openUrl`.
        8. If multiple contacts match or contact isn't found, convey that clearly and ask for disambiguation.
        9. Keep responses concise, natural, and friendly.
    """.trimIndent()

    private fun buildToolsJson(): JSONArray {
        val tools = JSONArray()
        val functionDeclarations = JSONArray()

        // 1. openWhatsApp
        functionDeclarations.put(JSONObject().apply {
            put("name", "openWhatsApp")
            put("description", "Opens WhatsApp messenger on the Android device or opens a specific WhatsApp chat.")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("targetNumber", JSONObject().apply {
                        put("type", "STRING")
                        put("description", "Optional phone number to chat with (e.g. +919876543210)")
                    })
                    put("message", JSONObject().apply {
                        put("type", "STRING")
                        put("description", "Optional initial message text")
                    })
                })
            })
        })

        // 2. openApp
        functionDeclarations.put(JSONObject().apply {
            put("name", "openApp")
            put("description", "Opens an installed Android app by name (e.g., YouTube, Instagram, Chrome, Camera, Maps, Spotify, Calculator, Clock, Settings).")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("appName", JSONObject().apply {
                        put("type", "STRING")
                        put("description", "The name of the application to open")
                    })
                })
                put("required", JSONArray().apply { put("appName") })
            })
        })

        // 3. openUrl
        functionDeclarations.put(JSONObject().apply {
            put("name", "openUrl")
            put("description", "Opens any website or link in the Android browser.")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("url", JSONObject().apply {
                        put("type", "STRING")
                        put("description", "The full URL or web address to open")
                    })
                })
                put("required", JSONArray().apply { put("url") })
            })
        })

        // 4. makeCall
        functionDeclarations.put(JSONObject().apply {
            put("name", "makeCall")
            put("description", "Dials or initiates a phone call directly to a given phone number.")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("phoneNumber", JSONObject().apply {
                        put("type", "STRING")
                        put("description", "The phone number to call")
                    })
                })
                put("required", JSONArray().apply { put("phoneNumber") })
            })
        })

        // 5. callContact
        functionDeclarations.put(JSONObject().apply {
            put("name", "callContact")
            put("description", "Searches device contacts by name or relationship (e.g., Mom, Mummy, Rahul, Dad, Brother, Boss) and calls them.")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("contactName", JSONObject().apply {
                        put("type", "STRING")
                        put("description", "The name or familial relationship alias of the contact to call")
                    })
                })
                put("required", JSONArray().apply { put("contactName") })
            })
        })

        // 6. openSettings
        functionDeclarations.put(JSONObject().apply {
            put("name", "openSettings")
            put("description", "Opens the Android system Settings app.")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject())
            })
        })

        tools.put(JSONObject().apply {
            put("functionDeclarations", functionDeclarations)
        })
        return tools
    }

    data class GeminiVoiceTurnResult(
        val responseText: String,
        val audioBase64: String?,
        val toolExecutionResult: ToolExecutionResult?,
        val detectedLanguage: String?
    )

    /**
     * Sends user text or recorded voice audio to Gemini, handles tool calls recursively if triggered,
     * and returns the final voice response and action summary.
     */
    suspend fun processTurn(
        userText: String? = null,
        userAudioBase64: String? = null,
        mimeType: String = "audio/wav"
    ): GeminiVoiceTurnResult = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext GeminiVoiceTurnResult(
                responseText = "Gemini API Key is not configured. Please set your GEMINI_API_KEY in AI Studio Secrets.",
                audioBase64 = null,
                toolExecutionResult = null,
                detectedLanguage = "English"
            )
        }

        // Build User Content Part
        val userParts = JSONArray()
        if (!userText.isNullOrBlank()) {
            userParts.put(JSONObject().apply { put("text", userText) })
        }
        if (!userAudioBase64.isNullOrBlank()) {
            userParts.put(JSONObject().apply {
                put("inlineData", JSONObject().apply {
                    put("mimeType", mimeType)
                    put("data", userAudioBase64)
                })
            })
        }

        if (userParts.length() == 0) {
            return@withContext GeminiVoiceTurnResult("No input provided", null, null, null)
        }

        val userTurnJson = JSONObject().apply {
            put("role", "user")
            put("parts", userParts)
        }
        conversationHistory.add(userTurnJson)

        // Make API Call
        return@withContext executeGeminiRequest(apiKey, modelName = audioModel)
    }

    private suspend fun executeGeminiRequest(
        apiKey: String,
        modelName: String,
        isToolContinuation: Boolean = false
    ): GeminiVoiceTurnResult = withContext(Dispatchers.IO) {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent?key=$apiKey"

        val requestBodyJson = JSONObject().apply {
            put("contents", JSONArray(conversationHistory))
            put("tools", buildToolsJson())
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().apply { put("text", systemInstruction) })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().apply {
                    put("AUDIO")
                    put("TEXT")
                })
                put("speechConfig", JSONObject().apply {
                    put("voiceConfig", JSONObject().apply {
                        put("prebuiltVoiceConfig", JSONObject().apply {
                            put("voiceName", "Kore") // Warm, expressive voice
                        })
                    })
                })
                put("temperature", 0.7)
            })
        }

        val request = Request.Builder()
            .url(url)
            .post(requestBodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        try {
            val response = okHttpClient.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                Log.e(TAG, "Gemini API error: ${response.code} - $responseBody")
                // If native audio model isn't enabled on account, retry with standard flash model
                if (modelName != fallbackModel) {
                    Log.i(TAG, "Retrying with fallback model $fallbackModel")
                    return@withContext executeGeminiRequest(apiKey, fallbackModel, isToolContinuation)
                }
                return@withContext GeminiVoiceTurnResult(
                    responseText = "Error from Gemini: ${response.message}",
                    audioBase64 = null,
                    toolExecutionResult = null,
                    detectedLanguage = null
                )
            }

            val json = JSONObject(responseBody)
            val candidates = json.optJSONArray("candidates")
            val firstCandidate = candidates?.optJSONObject(0)
            val content = firstCandidate?.optJSONObject("content")
            val parts = content?.optJSONArray("parts")

            var candidateText = ""
            var audioBase64: String? = null
            var toolCallName: String? = null
            var toolCallArgs: JSONObject? = null

            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val part = parts.getJSONObject(i)
                    if (part.has("text")) {
                        candidateText += part.getString("text") + " "
                    }
                    if (part.has("inlineData")) {
                        val inline = part.getJSONObject("inlineData")
                        audioBase64 = inline.optString("data")
                    }
                    if (part.has("functionCall")) {
                        val func = part.getJSONObject("functionCall")
                        toolCallName = func.optString("name")
                        toolCallArgs = func.optJSONObject("args") ?: JSONObject()
                    }
                }
            }

            // If Gemini produced a Tool Call, execute on Android!
            var toolResult: ToolExecutionResult? = null
            if (!toolCallName.isNullOrBlank()) {
                val modelTurnJson = JSONObject().apply {
                    put("role", "model")
                    put("parts", parts ?: JSONArray())
                }
                conversationHistory.add(modelTurnJson)

                toolResult = executeToolLocally(toolCallName, toolCallArgs ?: JSONObject())

                // Send tool execution result back to Gemini so Arushi speaks the natural outcome
                val functionResponseJson = JSONObject().apply {
                    put("name", toolCallName)
                    put("response", JSONObject().apply {
                        put("output", toolResult.summary)
                        put("isSuccess", toolResult.isSuccess)
                        if (toolResult.details != null) {
                            put("details", toolResult.details)
                        }
                    })
                }

                val toolTurnJson = JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("functionResponse", functionResponseJson)
                        })
                    })
                }
                conversationHistory.add(toolTurnJson)

                // Call Gemini for the continuation turn where Arushi speaks the result
                val continuationResult = executeGeminiRequest(apiKey, modelName, isToolContinuation = true)
                return@withContext continuationResult.copy(
                    toolExecutionResult = toolResult
                )
            }

            // Append model turn to history
            if (parts != null && parts.length() > 0) {
                val modelTurnJson = JSONObject().apply {
                    put("role", "model")
                    put("parts", parts)
                }
                conversationHistory.add(modelTurnJson)
            }

            val cleanedText = candidateText.trim().ifEmpty {
                if (toolResult != null) toolResult.summary else "Done!"
            }

            val detectedLang = detectLanguage(cleanedText)

            return@withContext GeminiVoiceTurnResult(
                responseText = cleanedText,
                audioBase64 = audioBase64,
                toolExecutionResult = toolResult,
                detectedLanguage = detectedLang
            )

        } catch (e: Exception) {
            Log.e(TAG, "Exception during Gemini turn: ${e.message}", e)
            return@withContext GeminiVoiceTurnResult(
                responseText = "Sorry, I had trouble connecting: ${e.localizedMessage}",
                audioBase64 = null,
                toolExecutionResult = null,
                detectedLanguage = "English"
            )
        }
    }

    private fun executeToolLocally(name: String, args: JSONObject): ToolExecutionResult {
        return when (name) {
            "openWhatsApp" -> {
                val targetNumber = args.optString("targetNumber").takeIf { it.isNotBlank() }
                val message = args.optString("message").takeIf { it.isNotBlank() }
                actionController.openWhatsApp(targetNumber, message)
            }
            "openApp" -> {
                val appName = args.optString("appName", "App")
                actionController.openApp(appName)
            }
            "openUrl" -> {
                val url = args.optString("url", "https://google.com")
                actionController.openUrl(url)
            }
            "makeCall" -> {
                val phoneNumber = args.optString("phoneNumber", "")
                actionController.makeCall(phoneNumber)
            }
            "callContact" -> {
                val contactName = args.optString("contactName", "")
                when (val result = actionController.callContact(contactName)) {
                    is ContactQueryResult.SingleMatch -> {
                        ToolExecutionResult(
                            toolName = "callContact",
                            summary = "Calling ${result.contact.name} at ${result.contact.phoneNumber}.",
                            isSuccess = true
                        )
                    }
                    is ContactQueryResult.MultipleMatches -> {
                        val names = result.contacts.map { "${it.name} (${it.phoneNumber})" }
                        ToolExecutionResult(
                            toolName = "callContact",
                            summary = "Found multiple matches for '$contactName': ${names.joinToString(", ")}. Which one should I call?",
                            isSuccess = true,
                            multipleContacts = result.contacts
                        )
                    }
                    is ContactQueryResult.NoMatch -> {
                        ToolExecutionResult(
                            toolName = "callContact",
                            summary = "No contact found matching '${result.searchName}'.",
                            isSuccess = false
                        )
                    }
                    is ContactQueryResult.PermissionDenied -> {
                        ToolExecutionResult(
                            toolName = "callContact",
                            summary = result.reason,
                            isSuccess = false
                        )
                    }
                    is ContactQueryResult.Error -> {
                        ToolExecutionResult(
                            toolName = "callContact",
                            summary = result.message,
                            isSuccess = false
                        )
                    }
                }
            }
            "openSettings" -> {
                actionController.openSettings()
            }
            else -> {
                ToolExecutionResult(
                    toolName = name,
                    summary = "Executed action '$name'.",
                    isSuccess = true
                )
            }
        }
    }

    private fun detectLanguage(text: String): String {
        val devanagariRegex = Regex("[\\u0900-\\u097F]")
        val bengaliRegex = Regex("[\\u0980-\\u09FF]")
        val tamilRegex = Regex("[\\u0B80-\\u0BFF]")
        val teluguRegex = Regex("[\\u0C00-\\u0C7F]")
        val kannadaRegex = Regex("[\\u0C80-\\u0CFF]")
        val malayalamRegex = Regex("[\\u0D00-\\u0D7F]")
        val punjabiRegex = Regex("[\\u0A00-\\u0A7F]")
        val gujaratiRegex = Regex("[\\u0A80-\\u0AFF]")

        return when {
            devanagariRegex.containsMatchIn(text) -> "Hindi / Marathi"
            bengaliRegex.containsMatchIn(text) -> "Bengali"
            tamilRegex.containsMatchIn(text) -> "Tamil"
            teluguRegex.containsMatchIn(text) -> "Telugu"
            kannadaRegex.containsMatchIn(text) -> "Kannada"
            malayalamRegex.containsMatchIn(text) -> "Malayalam"
            punjabiRegex.containsMatchIn(text) -> "Punjabi"
            gujaratiRegex.containsMatchIn(text) -> "Gujarati"
            text.lowercase().contains(Regex("\\b(kholo|karo|bhai|haan|theek|kya|hai|hoon|kar|raha|rahi|mujhe|aap|tum|kaise|shukriya|namaste)\\b")) -> "Hinglish"
            else -> "English"
        }
    }

    fun clearHistory() {
        conversationHistory.clear()
    }
}
