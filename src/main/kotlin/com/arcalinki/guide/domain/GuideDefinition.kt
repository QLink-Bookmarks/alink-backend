package com.arcalinki.guide.domain

private const val TIPS_TITLE = "ArcaLinki Tips 공개 폴더"
private const val TIPS_URL = "https://archivelink.app/folders/64"

enum class GuideDefinition(
    val title: String,
    val url: String,
    val tags: List<String>,
    val preview: GuidePreview,
    val page: GuidePage?,
) {
    TIPS(
        title = TIPS_TITLE,
        url = TIPS_URL,
        tags = listOf("ArcaLinki Tips"),
        preview =
            GuidePreview(
                thumbnailUrl =
                    "https://images.archivelink.app/dev-preview-888a164807359e5c27ece15b8afd3242641aa822a78b50c1aaf1762e72b37a35.png",
                faviconUrl = null,
                isVideo = false,
            ),
        page =
            GuidePage(
                text = TIPS_TEXT,
                title = TIPS_TITLE,
                siteName = "ArcaLinki",
                author = null,
                publishedAt = null,
                canonicalUrl = TIPS_URL,
                finalUrl = TIPS_URL,
                language = "ko",
                isTruncated = false,
            ),
    ),
}

private val TIPS_TEXT =
    """
    흩어진 북마크를 편리하게, 액션으로 이어지는 저장, 편리한 검색까지.
    북마크 아카이브 서비스 ArcaLinki의 팁 페이지입니다.
    문의사항 및 피드백 : 앱 내 설정 > 피드백

    이메일 문의 : [email protected]

    </aside>

    앱스토어 : https://apps.apple.com/kr/app/%EC%97%90%EC%9D%B4%EB%A7%81%ED%81%AC-alink-ai%EA%B0%80-%EB%8F%84%EC%99%80%EC%A3%BC%EB%8A%94-%EB%B6%81%EB%A7%88%ED%81%AC-%EC%95%84%EC%B9%B4%EC%9D%B4%EB%B8%8C/id6788230955

    웹 바로가기 : https://archivelink.app/

    문서를 클릭하면 더 자세히 볼 수 있어요

    가이드북
    """.trimIndent()
