package dev.hangulkeys.ime

import kotlin.math.pow

/**
 * 화면 키 줄의 색 조합. 미리 정한 것만 쓴다(사용자가 색을 직접 고르지는 않는다).
 * 색은 0xAARRGGBB 정수다. Android에 기대지 않아 단위 테스트로 대비를 검사한다.
 */
data class Theme(
    val id: String,
    val name: String,
    /** 키 줄 바탕. */
    val bg: Int,
    /** 키 배경. */
    val key: Int,
    /** 지우기 키처럼 구분되는 키의 배경. */
    val keyAlt: Int,
    /** 키 글자. */
    val text: Int,
    /** 꺼진 쉬프트 막대, 안내 문구처럼 흐린 표시. */
    val muted: Int,
    /** 한영 글자, 눌린 키 배경, 커서 이동 점. */
    val accent: Int,
    /** accent 배경 위의 글자. */
    val onAccent: Int,
    /** 터치 잠금 점. */
    val lock: Int,
    /** 쉬프트 한 번(자동 대문자 포함) 표시. 키 색과 색상이 겹치지 않게 테마마다 따로 고른다. */
    val shiftOnce: Int,
    /** 쉬프트 고정 표시. 한 번 표시와 한눈에 구별되는 색. */
    val shiftLock: Int,
) {
    companion object {
        const val DEFAULT_ID = "teal"

        private fun c(rgb: Long): Int = (0xFF000000L or rgb).toInt()

        val ALL: List<Theme> = listOf(
            Theme("teal", "청록 다크 (기본)", c(0x14171A), c(0x2A3037), c(0x3B424A), c(0xEEF1F3), c(0x7D848B), c(0x5EEAD4), c(0x0B1F1D), c(0xFCD34D), c(0x5EEAD4), c(0x6AB0FF)),
            Theme("black", "블랙", c(0x000000), c(0x1C1C1E), c(0x2C2C2E), c(0xFFFFFF), c(0x8E8E93), c(0xFFFFFF), c(0x000000), c(0xFFD60A), c(0x63E6E2), c(0xFF9F0A)),
            Theme("graphite", "그래파이트", c(0x2B2D31), c(0x4C4F55), c(0x3A3D42), c(0xFFFFFF), c(0x8E9299), c(0x8AB4F8), c(0x0B1B33), c(0xFCD34D), c(0x7FE3D0), c(0xFFB454)),
            Theme("ocean", "오션 블루", c(0x0F1B2D), c(0x1E3048), c(0x2B4263), c(0xE8F0FA), c(0x7C8DA6), c(0x6FA8FF), c(0x08182E), c(0xFFD166), c(0x5EEAD4), c(0xFFB454)),
            Theme("forest", "세이지 그린", c(0x121A15), c(0x233029), c(0x31443A), c(0xEAF2EC), c(0x7E9186), c(0x8FD3A0), c(0x0C2414), c(0xF5C84B), c(0xB6F36B), c(0x7CC4FF)),
            Theme("coral", "코랄", c(0x1C1514), c(0x352825), c(0x4A3833), c(0xF7ECE9), c(0x9A8680), c(0xFF8F7A), c(0x3A0F07), c(0xFFD166), c(0x6EE7D8), c(0xB9A2FF)),
            Theme("light", "라이트", c(0xD8DBE0), c(0xFFFFFF), c(0xB8BDC6), c(0x1B1D21), c(0x8A9099), c(0x0B7A6E), c(0xFFFFFF), c(0xB45309), c(0x0B7A6E), c(0xC2255C)),
            Theme("lavender", "라벤더", c(0xE6E0F5), c(0xF7F4FD), c(0xCFC5EA), c(0x221B36), c(0x8F86A8), c(0x6D4FD1), c(0xFFFFFF), c(0xB45309), c(0x0B7A6E), c(0xC2255C)),
            Theme("sand", "샌드", c(0xE9E1D3), c(0xFBF7EF), c(0xD3C7B3), c(0x2A2218), c(0x978B79), c(0x8A5A2B), c(0xFFFFFF), c(0xB45309), c(0x0B7A6E), c(0xC2255C)),
        )

        fun byId(id: String?): Theme = ALL.firstOrNull { it.id == id } ?: ALL.first { it.id == DEFAULT_ID }

        /** WCAG 대비(1~21). */
        fun contrast(a: Int, b: Int): Double {
            val la = luminance(a)
            val lb = luminance(b)
            return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
        }

        private fun luminance(color: Int): Double {
            fun ch(shift: Int): Double {
                val v = ((color shr shift) and 0xFF) / 255.0
                return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
        }
    }
}
