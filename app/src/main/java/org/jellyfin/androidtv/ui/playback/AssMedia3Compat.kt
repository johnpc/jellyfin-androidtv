@file:JvmName("AssMedia3Compat")

package org.jellyfin.androidtv.ui.playback

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.SubtitleParser
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.extractor.AssMatroskaExtractor
import io.github.peerless2012.ass.media.parser.AssNoOpSubtitleParser
import io.github.peerless2012.ass.media.parser.AssSubtitleParser
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
import java.util.function.Consumer

/*
 * Compatibility layer between io.github.peerless2012:ass-media (compiled against Media3 1.11) and
 * Media3 1.12+.
 *
 * Media3 1.12 changed [SubtitleParser.parse] to take a java.util.function.Consumer instead of
 * androidx.media3.common.util.Consumer. The ASS parsers in ass-media still only implement the old
 * overload, so when SubtitleTranscodingTrackOutput calls parse() through the interface the JVM
 * throws AbstractMethodError on the ExoPlayer loader thread and the whole app dies as soon as an
 * MKV with an ASS/SSA track is demuxed (libass enabled).
 *
 * These wrappers implement the new interface and forward to the old method on the concrete ASS
 * parser classes. Remove once ass-media publishes a build targeting Media3 1.12.
 */

/**
 * Wraps a [SubtitleParser] created by ass-media so it satisfies the Media3 1.12 interface.
 */
@OptIn(UnstableApi::class)
class AssSubtitleParserCompat(private val delegate: SubtitleParser) : SubtitleParser {
	override fun parse(
		data: ByteArray,
		offset: Int,
		length: Int,
		outputOptions: SubtitleParser.OutputOptions,
		output: Consumer<CuesWithTiming>,
	) {
		val legacyOutput = androidx.media3.common.util.Consumer<CuesWithTiming> { output.accept(it) }
		when (delegate) {
			// Direct (invokevirtual) calls to the pre-1.12 overload declared on the ASS classes
			is AssSubtitleParser -> delegate.parse(data, offset, length, outputOptions, legacyOutput)
			is AssNoOpSubtitleParser -> delegate.parse(data, offset, length, outputOptions, legacyOutput)
			// Anything else is assumed to be a native Media3 1.12 parser
			else -> delegate.parse(data, offset, length, outputOptions, output)
		}
	}

	override fun getCueReplacementBehavior(): Int = delegate.cueReplacementBehavior

	override fun reset() = delegate.reset()
}

/**
 * Wraps [AssSubtitleParserFactory] so every parser it creates goes through [AssSubtitleParserCompat].
 */
@OptIn(UnstableApi::class)
class AssSubtitleParserFactoryCompat(private val delegate: AssSubtitleParserFactory) : SubtitleParser.Factory {
	override fun supportsFormat(format: Format): Boolean = delegate.supportsFormat(format)

	override fun getCueReplacementBehavior(format: Format): Int = delegate.getCueReplacementBehavior(format)

	override fun create(format: Format): SubtitleParser = AssSubtitleParserCompat(delegate.create(format))
}

/**
 * Same as ass-media's `ExtractorsFactory.withAssMkvSupport`, but accepts any [SubtitleParser.Factory]
 * so the compat factory can be injected. Replaces [MatroskaExtractor] with [AssMatroskaExtractor]
 * in place to keep the extractor sniffing order.
 */
@OptIn(UnstableApi::class)
fun ExtractorsFactory.withAssMkvSupport(
	subtitleParserFactory: SubtitleParser.Factory,
	assHandler: AssHandler,
): ExtractorsFactory = ExtractorsFactory {
	createExtractors().map { extractor ->
		if (extractor is MatroskaExtractor) AssMatroskaExtractor(subtitleParserFactory, assHandler) else extractor
	}.toTypedArray()
}
