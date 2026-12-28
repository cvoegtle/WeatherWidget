package org.voegtle.weatherwidget.diagram

import kotlin.math.ceil

data class ChartDimensions(val width: Int, val height: Int)

object InteractiveChartHtmlProcessor {
    const val GOOGLE_DOCS_BASE_URL = "https://docs.google.com/"
    const val DEFAULT_CHART_WIDTH = 1100
    const val DEFAULT_CHART_HEIGHT = 400

    private val EMBED_CHART_DIV_REGEX = Regex(
        pattern = """<div\b[^>]*\bid\s*=\s*(['"])embed_chart\1[^>]*>""",
        option = RegexOption.IGNORE_CASE
    )
    private val STYLE_ATTR_REGEX = Regex(
        pattern = """\bstyle\s*=\s*(['"])(.*?)\1""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val WIDTH_STYLE_REGEX = Regex(
        pattern = """(?:^|[;\s])width\s*:\s*(\d+(?:\.\d+)?)\s*(?:px)?(?=[;\s]|$)""",
        option = RegexOption.IGNORE_CASE
    )
    private val HEIGHT_STYLE_REGEX = Regex(
        pattern = """(?:^|[;\s])height\s*:\s*(\d+(?:\.\d+)?)\s*(?:px)?(?=[;\s]|$)""",
        option = RegexOption.IGNORE_CASE
    )
    private val HEAD_OPEN_REGEX = Regex(
        pattern = """<head\b[^>]*>""",
        option = RegexOption.IGNORE_CASE
    )
    private val BODY_CLOSE_REGEX = Regex(
        pattern = """</body\s*>""",
        option = RegexOption.IGNORE_CASE
    )
    private val ESCAPED_STATIC_URL_REGEX = Regex("""(['"])\\/static\\/""")
    private val STATIC_URL_REGEX = Regex("""(['"])/static/""")

    internal fun absolutizeGoogleStaticUrls(html: String): String {
        val withEscapedFixed = ESCAPED_STATIC_URL_REGEX.replace(html) { match ->
            "${match.groupValues[1]}https:\\/\\/docs.google.com\\/static\\/"
        }
        return STATIC_URL_REGEX.replace(withEscapedFixed) { match ->
            "${match.groupValues[1]}https://docs.google.com/static/"
        }
    }

    fun extractDimensions(html: String): ChartDimensions {
        val divTag = EMBED_CHART_DIV_REGEX.find(html)?.value ?: return ChartDimensions(
            DEFAULT_CHART_WIDTH,
            DEFAULT_CHART_HEIGHT
        )
        val styleValue = STYLE_ATTR_REGEX.find(divTag)?.groupValues?.getOrNull(2) ?: return ChartDimensions(
            DEFAULT_CHART_WIDTH,
            DEFAULT_CHART_HEIGHT
        )

        val width = WIDTH_STYLE_REGEX.find(styleValue)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.toInt()
        val height = HEIGHT_STYLE_REGEX.find(styleValue)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.toInt()

        return ChartDimensions(
            width = if (width != null && width > 0) width else DEFAULT_CHART_WIDTH,
            height = if (height != null && height > 0) height else DEFAULT_CHART_HEIGHT
        )
    }

    fun computeFitViewportWidth(
        chartWidth: Int,
        chartHeight: Int,
        containerWidthPx: Int,
        containerHeightPx: Int
    ): Int {
        if (containerWidthPx <= 0 || containerHeightPx <= 0) {
            return chartWidth.coerceAtLeast(1)
        }
        val heightDrivenWidth = ceil(
            (chartHeight.toDouble() * containerWidthPx.toDouble()) / containerHeightPx.toDouble()
        ).toInt()
        return maxOf(chartWidth, heightDrivenWidth, 1)
    }

    fun prepareHtmlForWebView(rawHtml: String, viewportWidth: Int): String {
        val absolutizedHtml = absolutizeGoogleStaticUrls(rawHtml)
        val safeViewportWidth = viewportWidth.coerceAtLeast(1)
        val baseTag = if (!absolutizedHtml.contains("<base", ignoreCase = true)) {
            """<base href="$GOOGLE_DOCS_BASE_URL">"""
        } else {
            ""
        }

        val headInjection = buildString {
            append(baseTag)
            append("""<meta name="viewport" content="width=$safeViewportWidth, user-scalable=yes">""")
            append(
                """<style>""" +
                    """html, body { margin: 0 !important; padding: 0 !important; background: transparent !important; width: 100%; min-height: 100vh; display: flex; align-items: center; justify-content: center; overflow: auto; }""" +
                    """#embed_chart { flex-shrink: 0; background: #ffffff; border-radius: 4px; box-shadow: 0 1px 4px rgba(0, 0, 0, 0.12); }""" +
                    """</style>"""
            )
        }

        val withHead = HEAD_OPEN_REGEX.find(absolutizedHtml)?.let { match ->
            absolutizedHtml.replaceRange(match.range, match.value + headInjection)
        } ?: (headInjection + absolutizedHtml)

        val scriptInjection = buildBridgeScript()
        return BODY_CLOSE_REGEX.find(withHead)?.let { match ->
            withHead.replaceRange(match.range, scriptInjection + match.value)
        } ?: (withHead + scriptInjection)
    }

    private fun buildBridgeScript(): String {
        return """
            <script>
            (function() {
              var renderedReported = false;
              var reportScheduled = false;

              function hasRenderedChart(container) {
                if (!container) return false;
                var el = container.querySelector('svg, canvas, img');
                if (!el) return false;
                var tag = (el.tagName || '').toLowerCase();
                if (tag === 'img') {
                  return !!el.complete && el.naturalWidth > 0;
                }
                if (tag === 'canvas' && el.width > 0 && el.height > 0) {
                  return true;
                }
                var rect = el.getBoundingClientRect();
                return rect.width > 0 && rect.height > 0;
              }

              function notifyRendered() {
                if (renderedReported || reportScheduled) return;
                var container = document.getElementById('embed_chart');
                if (hasRenderedChart(container)) {
                  reportScheduled = true;
                  var report = function() {
                    if (renderedReported) return;
                    renderedReported = true;
                    if (window.AndroidChartBridge && typeof window.AndroidChartBridge.onChartRendered === 'function') {
                      window.AndroidChartBridge.onChartRendered();
                    }
                  };
                  if (typeof requestAnimationFrame === 'function') {
                    requestAnimationFrame(report);
                  } else {
                    report();
                  }
                }
              }

              notifyRendered();
              var observerTarget = document.getElementById('embed_chart') || document.body || document.documentElement;
              if (observerTarget && typeof MutationObserver !== 'undefined') {
                var observer = new MutationObserver(function() {
                  notifyRendered();
                  if (renderedReported || reportScheduled) {
                    observer.disconnect();
                  }
                });
                observer.observe(observerTarget, { childList: true, subtree: true });
              }

              if (typeof window.onChartsExportApiLoad === 'function') {
                var originalOnChartsExportApiLoad = window.onChartsExportApiLoad;
                window.onChartsExportApiLoad = function() {
                  var result = originalOnChartsExportApiLoad.apply(this, arguments);
                  notifyRendered();
                  setTimeout(notifyRendered, 50);
                  return result;
                };
              }

              function sendPngResult(base64) {
                if (window.AndroidChartBridge && typeof window.AndroidChartBridge.onPngExported === 'function') {
                  window.AndroidChartBridge.onPngExported(base64 || '');
                }
              }

              function parseDimension(value) {
                var parsed = parseFloat(value);
                return (!isNaN(parsed) && parsed > 0) ? parsed : 0;
              }

              function exportCanvasDataUrl(canvas) {
                var dataUrl = canvas.toDataURL('image/png');
                var commaIdx = dataUrl.indexOf(',');
                sendPngResult(commaIdx >= 0 ? dataUrl.substring(commaIdx + 1) : '');
              }

              window.exportChartAsPng = function(scale) {
                try {
                  var exportScale = (typeof scale === 'number' && scale > 0) ? scale : 2;
                  var container = document.getElementById('embed_chart');
                  var svg = container ? container.querySelector('svg') : document.querySelector('svg');
                  if (svg) {
                    var rect = svg.getBoundingClientRect();
                    var width = parseDimension(svg.getAttribute('width')) || Math.ceil(rect.width);
                    var height = parseDimension(svg.getAttribute('height')) || Math.ceil(rect.height);
                    if (width <= 0 || height <= 0) {
                      sendPngResult('');
                      return;
                    }

                    var clone = svg.cloneNode(true);
                    if (!clone.getAttribute('xmlns')) {
                      clone.setAttribute('xmlns', 'http://www.w3.org/2000/svg');
                    }
                    clone.setAttribute('width', String(width));
                    clone.setAttribute('height', String(height));

                    var serializer = new XMLSerializer();
                    var svgString = serializer.serializeToString(clone);

                    var canvas = document.createElement('canvas');
                    canvas.width = Math.ceil(width * exportScale);
                    canvas.height = Math.ceil(height * exportScale);
                    var ctx = canvas.getContext('2d');
                    if (!ctx) {
                      sendPngResult('');
                      return;
                    }

                    var objectUrl = null;
                    var usedDataFallback = false;
                    var img = new Image();

                    function finishWithCanvas() {
                      try {
                        ctx.fillStyle = '#ffffff';
                        ctx.fillRect(0, 0, canvas.width, canvas.height);
                        ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
                        exportCanvasDataUrl(canvas);
                      } catch (err) {
                        sendPngResult('');
                      } finally {
                        if (objectUrl && typeof URL !== 'undefined' && URL.revokeObjectURL) {
                          URL.revokeObjectURL(objectUrl);
                        }
                      }
                    }

                    img.onload = finishWithCanvas;
                    img.onerror = function() {
                      if (objectUrl && typeof URL !== 'undefined' && URL.revokeObjectURL) {
                        URL.revokeObjectURL(objectUrl);
                        objectUrl = null;
                      }
                      if (!usedDataFallback) {
                        usedDataFallback = true;
                        img.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svgString);
                      } else {
                        sendPngResult('');
                      }
                    };

                    try {
                      var blob = new Blob([svgString], { type: 'image/svg+xml;charset=utf-8' });
                      objectUrl = URL.createObjectURL(blob);
                      img.src = objectUrl;
                    } catch (blobErr) {
                      usedDataFallback = true;
                      img.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svgString);
                    }
                    return;
                  }

                  var sourceCanvas = container ? container.querySelector('canvas') : document.querySelector('canvas');
                  if (sourceCanvas && sourceCanvas.width > 0 && sourceCanvas.height > 0) {
                    var outCanvas = document.createElement('canvas');
                    outCanvas.width = sourceCanvas.width;
                    outCanvas.height = sourceCanvas.height;
                    var outCtx = outCanvas.getContext('2d');
                    if (!outCtx) {
                      sendPngResult('');
                      return;
                    }
                    outCtx.fillStyle = '#ffffff';
                    outCtx.fillRect(0, 0, outCanvas.width, outCanvas.height);
                    outCtx.drawImage(sourceCanvas, 0, 0);
                    exportCanvasDataUrl(outCanvas);
                    return;
                  }

                  var sourceImg = container ? container.querySelector('img') : document.querySelector('img');
                  if (sourceImg && sourceImg.complete && sourceImg.naturalWidth > 0 && sourceImg.naturalHeight > 0) {
                    var imgCanvas = document.createElement('canvas');
                    imgCanvas.width = sourceImg.naturalWidth;
                    imgCanvas.height = sourceImg.naturalHeight;
                    var imgCtx = imgCanvas.getContext('2d');
                    if (!imgCtx) {
                      sendPngResult('');
                      return;
                    }
                    imgCtx.fillStyle = '#ffffff';
                    imgCtx.fillRect(0, 0, imgCanvas.width, imgCanvas.height);
                    imgCtx.drawImage(sourceImg, 0, 0);
                    exportCanvasDataUrl(imgCanvas);
                    return;
                  }

                  sendPngResult('');
                } catch (e) {
                  sendPngResult('');
                }
              };
            })();
            </script>
        """.trimIndent()
    }
}
