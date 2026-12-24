package org.jellyfin.androidtv.ui.playback

import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.SubtitleParser
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.extractor.AssMatroskaExtractor
import io.github.peerless2012.ass.media.parser.AssNoOpSubtitleParser
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.util.function.Consumer

class AssMedia3CompatTest : FunSpec({
	val data = ByteArray(0)
	val allCues = SubtitleParser.OutputOptions.allCues()
	val noopOutput = Consumer<CuesWithTiming> {}

	test("ass-media parser called through the Media3 1.12 interface is binary incompatible") {
		// Canary: when this stops throwing, ass-media targets Media3 1.12 and AssMedia3Compat can be deleted.
		val parser: SubtitleParser = AssNoOpSubtitleParser()

		shouldThrow<AbstractMethodError> {
			parser.parse(data, 0, 0, allCues, noopOutput)
		}
	}

	test("compat wrapper forwards parse to the ass-media parser without AbstractMethodError") {
		val parser: SubtitleParser = AssSubtitleParserCompat(AssNoOpSubtitleParser())

		shouldNotThrowAny {
			parser.parse(data, 0, 0, allCues, noopOutput)
		}
	}

	test("compat wrapper passes through cue replacement behavior and reset") {
		val delegate = mockk<SubtitleParser>(relaxed = true)
		every { delegate.cueReplacementBehavior } returns Format.CUE_REPLACEMENT_BEHAVIOR_REPLACE
		val parser = AssSubtitleParserCompat(delegate)

		parser.cueReplacementBehavior shouldBe Format.CUE_REPLACEMENT_BEHAVIOR_REPLACE
		parser.reset()

		verify(exactly = 1) { delegate.reset() }
	}

	test("compat factory wraps created parsers and delegates format checks") {
		val format = Format.Builder().setSampleMimeType(MimeTypes.TEXT_SSA).build()
		val delegate = mockk<AssSubtitleParserFactory>()
		every { delegate.supportsFormat(format) } returns true
		every { delegate.getCueReplacementBehavior(format) } returns Format.CUE_REPLACEMENT_BEHAVIOR_MERGE
		every { delegate.create(format) } returns AssNoOpSubtitleParser()
		val factory = AssSubtitleParserFactoryCompat(delegate)

		factory.supportsFormat(format) shouldBe true
		factory.getCueReplacementBehavior(format) shouldBe Format.CUE_REPLACEMENT_BEHAVIOR_MERGE
		factory.create(format).shouldBeInstanceOf<AssSubtitleParserCompat>()
	}

	test("withAssMkvSupport swaps MatroskaExtractor in place and keeps the others") {
		val base = ExtractorsFactory { arrayOf<Extractor>(Mp4Extractor(SubtitleParser.Factory.UNSUPPORTED), MatroskaExtractor(SubtitleParser.Factory.UNSUPPORTED)) }
		val assHandler = mockk<AssHandler>()

		val extractors = base.withAssMkvSupport(SubtitleParser.Factory.UNSUPPORTED, assHandler).createExtractors()

		extractors.size shouldBe 2
		extractors[0].shouldBeInstanceOf<Mp4Extractor>()
		extractors[1].shouldBeInstanceOf<AssMatroskaExtractor>()
	}
})
