package com.jeiel85.sseolmae.view

import com.jeiel85.sseolmae.core.Gear
import com.jeiel85.sseolmae.core.Pal
import com.jeiel85.sseolmae.core.Place as Spot
import com.jeiel85.sseolmae.core.Sled
import com.jeiel85.sseolmae.core.Trick

/** What things are called and what they do. */
object Words {
    fun name(p: Spot) = when (p) { Spot.PINES -> "소나무 숲"; Spot.VILLAGE -> "산골 마을"; Spot.ICE -> "얼음골"; Spot.NIGHT -> "달밤 야영지" }
    fun name(p: Pal) = when (p) { Pal.DOG -> "누렁이"; Pal.GRANNY -> "할머니"; Pal.BEAR -> "곰"; Pal.WRESTLER -> "씨름 장사"; Pal.PENGUIN -> "펭귄"; Pal.DEER -> "사슴"; Pal.GOBLIN -> "도깨비"; Pal.PIG -> "아기 돼지" }
    fun effect(p: Pal) = when (p) { Pal.DOG -> "동전이 멀리서도 달려와요"; Pal.GRANNY -> "산장에서 점수를 더 받아요"; Pal.BEAR -> "부딪힘을 대신 버텨 줘요"; Pal.WRESTLER -> "앞을 막은 것을 가끔 부숴요"; Pal.PENGUIN -> "얼음에서 덜 미끄러져요"; Pal.DEER -> "썰매가 조금 빨라져요"; Pal.GOBLIN -> "동전을 더 쳐줘요"; Pal.PIG -> "신나게가 빨리 차요" }
    fun name(t: Trick) = when (t) { Trick.WAX -> "양초 칠"; Trick.EDGE -> "쇠날"; Trick.BELL -> "부르는 종"; Trick.COCOA -> "코코아"; Trick.HELMET -> "헬멧"; Trick.WHISTLE -> "호루라기"; Trick.SPRING -> "용수철"; Trick.DRUM -> "북소리"; Trick.ROCKET -> "폭죽"; Trick.SHOVEL -> "눈삽"; Trick.ROPE -> "갈고리 밧줄"; Trick.TWINS -> "쌍둥이"; Trick.PIGGY -> "저금통" }
    fun effect(t: Trick) = when (t) {
        Trick.WAX -> "아슬아슬하게 스치면 더 빨라져요"; Trick.EDGE -> "더 빨리 꺾고 얼음에서 덜 미끄러져요"; Trick.BELL -> "동전이 더 멀리서 달려와요"; Trick.COCOA -> "언덕마다 3미터 더 앞서 시작해요"; Trick.HELMET -> "언덕마다 첫 부딪힘을 막아 줘요"; Trick.WHISTLE -> "기다리는 친구가 더 많아져요"
        Trick.SPRING -> "더 높이 뛰고, 내려앉으며 둘레를 부숴요"; Trick.DRUM -> "신나게가 더 빨리 차요"; Trick.ROCKET -> "신나게가 더 오래가요"; Trick.SHOVEL -> "눈사람에게서 더 많이 얻어요"; Trick.ROPE -> "친구를 놓치면 눈사태가 더 오래 멈칫해요"; Trick.TWINS -> "태운 친구가 가끔 하나를 더 데려와요"; Trick.PIGGY -> "끝나고 동전을 더 받아요"
    }
    fun name(g: Gear) = when (g) { Gear.COCOA -> "보온병"; Gear.BELL -> "썰매 방울"; Gear.HORN -> "뿔피리"; Gear.FRIEND -> "단짝"; Gear.PURSE -> "동전 지갑" }
    fun effect(g: Gear, n: Int) = when (g) { Gear.COCOA -> "눈사태보다 ${if (n % 2 == 0) "${n * 3 / 2}" else "${n * 3 / 2}.5"}미터 더 앞서 시작해요"; Gear.BELL -> "동전이 ${n}단계 더 멀리서 달려와요"; Gear.HORN -> "신나게가 ${8 * n}% 빨리 차요"; Gear.FRIEND -> "친구 ${n}명을 태우고 시작해요"; Gear.PURSE -> "끝나고 받는 동전이 ${20 * n}% 늘어요" }
    fun name(s: Sled) = when (s) { Sled.SACK -> "쌀 포대"; Sled.BASIN -> "고무 대야"; Sled.TUBE -> "튜브"; Sled.WOOD -> "나무 썰매"; Sled.BATH -> "욕조"; Sled.DRUM -> "북" }
    fun effect(s: Sled) = s.trick?.let { "'${name(it)}'${if (last(name(it))) "을" else "를"} 가지고 시작해요" } ?: "처음부터 타던 것"
    /** Whether a word ends in a consonant. */
    private fun last(s: String) = s.last().let { it in '가'..'힣' && (it - '가') % 28 != 0 }
}
