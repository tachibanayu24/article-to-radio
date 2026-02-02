package com.tachibanayu24.articletoradio.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 日付・時間フォーマット用ユーティリティ
 */
object DateFormatter {
    private val cardFormat = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault())
    private val shortDateFormat = SimpleDateFormat("M/d", Locale.getDefault())
    private val historyFormat = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault())

    /**
     * カード表示用の日付フォーマット（MM/dd HH:mm）
     * @param timestamp UNIXタイムスタンプ（ミリ秒）
     * @return フォーマットされた日付文字列
     */
    fun formatCardDate(timestamp: Long): String = cardFormat.format(Date(timestamp))

    /**
     * 短い日付フォーマット（M/d）
     * @param timestamp UNIXタイムスタンプ（ミリ秒）
     * @return フォーマットされた日付文字列
     */
    fun formatShortDate(timestamp: Long): String = shortDateFormat.format(Date(timestamp))

    /**
     * 履歴画面用の日付フォーマット（yyyy/MM/dd HH:mm）
     * @param timestamp UNIXタイムスタンプ（ミリ秒）
     * @return フォーマットされた日付文字列
     */
    fun formatHistoryDate(timestamp: Long): String = historyFormat.format(Date(timestamp))

    /**
     * 再生時間フォーマット（m:ss）
     * @param ms 再生時間（ミリ秒）
     * @return フォーマットされた時間文字列
     */
    fun formatPlaybackTime(ms: Long): String {
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%d:%02d".format(minutes, seconds)
    }
}
