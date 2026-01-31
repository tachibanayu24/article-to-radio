package com.tachibanayu24.articletoradio.util

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

data class CharacterInfo(
    val id: String,           // ディレクトリ名: zundamon, metan, tsumugi, hau
    val displayName: String,  // 表示名: ずんだもん, 四国めたん, etc.
    val voicevoxName: String  // VOICEVOX用の名前
)

object CharacterUtil {
    val characters = listOf(
        CharacterInfo("zundamon", "ずんだもん", "ずんだもん"),
        CharacterInfo("metan", "四国めたん", "四国めたん"),
        CharacterInfo("tsumugi", "春日部つむぎ", "春日部つむぎ"),
        CharacterInfo("hau", "雨晴はう", "雨晴はう"),
    )

    fun getCharacterById(id: String): CharacterInfo {
        return characters.find { it.id == id } ?: characters.first()
    }

    fun getCharacterByVoicevoxName(name: String): CharacterInfo {
        return characters.find { it.voicevoxName == name } ?: characters.first()
    }

    fun getCharacterIds(): List<String> = characters.map { it.id }

    /**
     * キャラクター画像を読み込む
     * @param emotion neutral, excited, serious, happy, sad, question, adult_1, adult_2, adult_3
     */
    fun loadCharacterImage(context: Context, characterId: String, emotion: String = "neutral"): ImageBitmap? {
        return try {
            val assetPath = "characters/$characterId/$emotion.png"
            context.assets.open(assetPath).use { inputStream ->
                BitmapFactory.decodeStream(inputStream)?.asImageBitmap()
            }
        } catch (e: Exception) {
            // フォールバック: neutralを試す
            try {
                val assetPath = "characters/$characterId/neutral.png"
                context.assets.open(assetPath).use { inputStream ->
                    BitmapFactory.decodeStream(inputStream)?.asImageBitmap()
                }
            } catch (e: Exception) {
                null
            }
        }
    }
}
