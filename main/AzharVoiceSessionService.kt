package com.azhar.aiassistant
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
class AzharVoiceSessionService : VoiceInteractionSessionService() { override fun onNewSession(args: android.os.Bundle?): VoiceInteractionSession = AzharVoiceSession(this) }
