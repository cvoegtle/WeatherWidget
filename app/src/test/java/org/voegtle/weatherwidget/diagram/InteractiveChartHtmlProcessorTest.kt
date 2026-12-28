package org.voegtle.weatherwidget.diagram

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InteractiveChartHtmlProcessorTest {

    @Test
    fun extractDimensions_readsSheet1Snippet() {
        val html = """<html><head></head><body><div id="embed_chart" style='width:1096;height:371;overflow:hidden;'></div></body></html>"""
        assertEquals(ChartDimensions(1096, 371), InteractiveChartHtmlProcessor.extractDimensions(html))
    }

    @Test
    fun extractDimensions_readsSheet2Snippet() {
        val html = """<html><head></head><body><div id="embed_chart" style='width:1114;height:371;overflow:hidden;'></div></body></html>"""
        assertEquals(ChartDimensions(1114, 371), InteractiveChartHtmlProcessor.extractDimensions(html))
    }

    @Test
    fun extractDimensions_handlesReversedAttributeOrderAndPxUnits() {
        val html = """<div style="height: 480px; width: 960px;" id='embed_chart'></div>"""
        assertEquals(ChartDimensions(960, 480), InteractiveChartHtmlProcessor.extractDimensions(html))
    }

    @Test
    fun extractDimensions_fallsBackWhenMissingStyleOrDiv() {
        assertEquals(
            ChartDimensions(
                InteractiveChartHtmlProcessor.DEFAULT_CHART_WIDTH,
                InteractiveChartHtmlProcessor.DEFAULT_CHART_HEIGHT
            ),
            InteractiveChartHtmlProcessor.extractDimensions("<html><body><div id=\"embed_chart\"></div></body></html>")
        )
        assertEquals(
            ChartDimensions(
                InteractiveChartHtmlProcessor.DEFAULT_CHART_WIDTH,
                InteractiveChartHtmlProcessor.DEFAULT_CHART_HEIGHT
            ),
            InteractiveChartHtmlProcessor.extractDimensions("<html><body>No chart here</body></html>")
        )
    }

    @Test
    fun computeFitViewportWidth_handlesPortraitAndLandscape() {
        // Portrait phone: chart width dominates
        assertEquals(1114, InteractiveChartHtmlProcessor.computeFitViewportWidth(1114, 371, 1080, 2000))
        // Wide landscape with very wide chart: chart width still dominates (371 * 2.2 = 816.2 <= 1114)
        assertEquals(1114, InteractiveChartHtmlProcessor.computeFitViewportWidth(1114, 371, 2200, 1000))
        // Landscape with taller chart: height-driven width dominates (450 * 2.2 = 990)
        assertEquals(990, InteractiveChartHtmlProcessor.computeFitViewportWidth(600, 450, 2200, 1000))
    }

    @Test
    fun computeFitViewportWidth_handlesNonPositiveContainer() {
        assertEquals(1114, InteractiveChartHtmlProcessor.computeFitViewportWidth(1114, 371, 0, 2000))
        assertEquals(1114, InteractiveChartHtmlProcessor.computeFitViewportWidth(1114, 371, 1080, 0))
    }

    @Test
    fun prepareHtmlForWebView_injectsBaseViewportStylesAndBridge() {
        val rawHtml = """<html><head><title>Chart</title></head><body><div id="embed_chart" style="width:1114;height:371;"></div></body></html>"""
        val processed = InteractiveChartHtmlProcessor.prepareHtmlForWebView(rawHtml, 1114)

        assertTrue(processed.contains("""<base href="https://docs.google.com/">"""))
        assertTrue(processed.contains("""<meta name="viewport" content="width=1114, user-scalable=yes">"""))
        assertTrue(processed.contains("background: transparent !important;"))
        assertTrue(processed.contains("window.exportChartAsPng"))
        assertTrue(processed.contains("AndroidChartBridge"))
        assertTrue(processed.contains("querySelector('svg, canvas, img')"))
        assertTrue(processed.contains("querySelector('canvas')"))
        assertTrue(processed.contains("onChartsExportApiLoad"))
    }

    @Test
    fun prepareHtmlForWebView_doesNotDuplicateExistingBaseTag() {
        val rawHtml = """<html><head><base href="https://docs.google.com/"></head><body><div id="embed_chart"></div></body></html>"""
        val processed = InteractiveChartHtmlProcessor.prepareHtmlForWebView(rawHtml, 1200)

        val baseCount = Regex("<base\\b", RegexOption.IGNORE_CASE).findAll(processed).count()
        assertEquals(1, baseCount)
        assertTrue(processed.contains("""<meta name="viewport" content="width=1200, user-scalable=yes">"""))
    }

    @Test
    fun diagramEnum_allEntriesProduceValidInteractiveUrlsAndFilenames() {
        val entries = DiagramEnum.values()
        assertEquals(66, entries.size)

        val urlPattern = Regex("""^https://docs\.google\.com/spreadsheets/d/[A-Za-z0-9_-]+/pubchart\?oid=\d+&format=interactive$""")
        entries.forEach { entry ->
            assertTrue("Invalid URL for $entry: ${entry.interactiveUrl}", urlPattern.matches(entry.interactiveUrl))
            assertEquals("${entry.name}.html", entry.htmlFilename)
            assertEquals("${entry.name}.png", entry.filename)
            assertTrue(entry.sheet == DiagramSheet.LONGTERM || entry.sheet == DiagramSheet.SHORTTERM)
        }
        assertEquals(DiagramSheet.LONGTERM, DiagramEnum.summerdays.sheet)
        assertEquals(DiagramSheet.SHORTTERM, DiagramEnum.temperature7days.sheet)
    }

    @Test
    fun diagramFetcher_validatesInteractiveHtml() {
        assertTrue(DiagramFetcher.isValidInteractiveHtml("<html><body><div id='embed_chart'></div></body></html>"))
        assertTrue(DiagramFetcher.isValidInteractiveHtml("<div id='embed_chart'></div>"))
        assertFalse(DiagramFetcher.isValidInteractiveHtml(""))
        assertFalse(DiagramFetcher.isValidInteractiveHtml("   "))
        assertFalse(DiagramFetcher.isValidInteractiveHtml("\u0089PNG\r\n\u001a\n"))
    }

    @Test
    fun prepareHtmlForWebView_absolutizesGoogleStaticUrlsWithoutDoublePrefixing() {
        val rawHtml = """
            <html>
            <head>
              <link href='/static/spreadsheets2/client/css/test.css' rel='stylesheet'>
            </head>
            <body>
              <div id="embed_chart" style="width:1114;height:371;"></div>
              <script>
                CHARTS_EXPORT_URI.push('\/static\/spreadsheets2\/client\/js\/3874492123-ChartsExportJ2cl_j2cl_core.js');
                var alreadyAbs = 'https://docs.google.com/static/spreadsheets2/client/js/existing.js';
              </script>
              <script src="/static/spreadsheets2/client/js/bootstrap.js"></script>
            </body>
            </html>
        """.trimIndent()

        val processed = InteractiveChartHtmlProcessor.prepareHtmlForWebView(rawHtml, 1114)

        assertTrue(
            processed.contains("'https:\\/\\/docs.google.com\\/static\\/spreadsheets2\\/client\\/js\\/3874492123-ChartsExportJ2cl_j2cl_core.js'")
        )
        assertTrue(processed.contains("href='https://docs.google.com/static/spreadsheets2/client/css/test.css'"))
        assertTrue(processed.contains("""src="https://docs.google.com/static/spreadsheets2/client/js/bootstrap.js""""))
        assertTrue(processed.contains("'https://docs.google.com/static/spreadsheets2/client/js/existing.js'"))
        assertFalse(processed.contains("https://docs.google.com/https://docs.google.com"))
    }
}
