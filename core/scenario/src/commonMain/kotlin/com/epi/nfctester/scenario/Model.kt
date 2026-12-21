package com.epi.nfctester.scenario

import com.epi.nfctester.emv.CryptogramType
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonClassDiscriminator
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Scenario file, format `nfc-tester-scenario/1` (05-scenario-format.md). JSON keys are snake case. */
@Serializable
data class Scenario(
    val format: String,
    val id: String,
    val number: Int,
    val title: String,
    val summary: String,
    val notes: String? = null,
    val status: ScenarioStatus = ScenarioStatus.UNCONFIRMED,
    val tags: List<String> = emptyList(),
    val environments: List<String> = emptyList(),
    val instructions: List<String> = emptyList(),
    val parameters: List<Parameter> = emptyList(),
    val terminal: TerminalConfig? = null,
    val outcomes: List<ScenarioOutcome>,
    val flow: List<FlowItem>,
) {
    val taps: List<TapItem> get() = flow.filterIsInstance<TapItem>()

    /** Tap id, defaulting to `tap<n>` (1 based, counting taps only). */
    fun tapId(tap: TapItem): String = tap.id ?: "tap${taps.indexOf(tap) + 1}"

    companion object {
        const val FORMAT = "nfc-tester-scenario/1"
    }
}

@Serializable
enum class ScenarioStatus {
    @SerialName("confirmed") CONFIRMED,
    @SerialName("unconfirmed") UNCONFIRMED,
    @SerialName("disabled") DISABLED,
}

@Serializable
@JsonClassDiscriminator("type")
sealed interface FlowItem

/** The phone is on the reader (05 section 4.1). */
@Serializable
@SerialName("tap")
data class TapItem(
    val id: String? = null,
    val label: String? = null,
    val prompt: String? = null,
    val waitForPhoneS: Int? = null,
    val steps: List<Step>,
    val end: TapEnd = TapEnd.LIFT,
    val liftTimeoutS: Int = 10,
    val fallback: TapFallback = TapFallback.FIELD_CYCLE,
) : FlowItem

@Serializable
enum class TapEnd {
    @SerialName("lift") LIFT,
    @SerialName("none") NONE,
}

@Serializable
enum class TapFallback {
    @SerialName("field_cycle") FIELD_CYCLE,
    @SerialName("none") NONE,
}

/** Time between taps, field on, nothing sent. */
@Serializable
@SerialName("wait")
data class WaitItem(
    val label: String? = null,
    val durationMs: IntOrParam,
    val critical: Boolean = false,
    val message: String? = null,
) : FlowItem

@Serializable
@SerialName("message")
data class MessageItem(val text: String, val requireAck: Boolean = false) : FlowItem

@Serializable
enum class StepOp(val defaultLabel: String) {
    @SerialName("apdu") APDU("APDU"),
    @SerialName("select_ppse") SELECT_PPSE("SELECT PPSE"),
    @SerialName("select_aid") SELECT_AID("SELECT AID"),
    @SerialName("gpo") GPO("GPO"),
    @SerialName("read_records") READ_RECORDS("READ RECORD"),
    @SerialName("generate_ac") GENERATE_AC("GENERATE AC"),
    @SerialName("field_off") FIELD_OFF("RF field off"),
    @SerialName("send_until_lift") SEND_UNTIL_LIFT("Send until lift"),
}

/**
 * One step inside a tap (05 section 4.2). One class for every op, so the editor can switch ops; the
 * validator rejects keys that do not belong to the op.
 */
@Serializable
data class Step(
    val op: StepOp,
    val id: String? = null,
    val label: String? = null,
    val message: String? = null,
    val repeat: Int? = null,
    val expect: Expect? = null,
    val breakpoint: Boolean? = null,
    val delayBeforeMs: IntOrParam? = null,
    val criticalDelay: Boolean? = null,
    val hex: String? = null,
    val aid: String? = null,
    val fallbackAid: String? = null,
    val fallbackData: String? = null,
    val fallbackAfl: String? = null,
    val terminal: TerminalConfig? = null,
    val request: CryptogramType? = null,
    /** generate_ac: ask for Combined Data Authentication (P1 bit 10, e.g. ARQC 80 becomes 90). */
    val cda: Boolean? = null,
    val onAfterMs: IntOrParam? = null,
    val intervalMs: Int? = null,
    val timeoutS: Int? = null,
) {
    val displayLabel: String get() = label ?: op.defaultLabel
}

/** Preconditions the reader must provoke (05 section 4.3). A miss makes the run INCONCLUSIVE. */
@Serializable
data class Expect(
    @Serializable(with = StringOrListSerializer::class) val sw: List<String>? = null,
    val cryptogram: CryptogramType? = null,
    val walletFlags: List<String>? = null,
    val tagsPresent: List<String>? = null,
)

/** Terminal data for a scenario or one command (05 section 5). */
@Serializable
data class TerminalConfig(
    val amountMinor: IntOrParam? = null,
    val amountOtherMinor: IntOrParam? = null,
    val currency: String? = null,
    val country: String? = null,
    val transactionType: String? = null,
    val terminalType: String? = null,
    val ttq: String? = null,
    val merchantName: String? = null,
    val tags: Map<String, String>? = null,
)

@Serializable
data class Parameter(
    val id: String,
    val label: String,
    val type: ParameterType,
    val default: JsonPrimitive? = null,
    val min: Long? = null,
    val max: Long? = null,
)

@Serializable
enum class ParameterType {
    @SerialName("duration_ms") DURATION_MS,
    @SerialName("int") INT,
    @SerialName("amount_minor") AMOUNT_MINOR,
    @SerialName("string") STRING,
}

@Serializable
data class ScenarioOutcome(
    val id: String,
    val question: String,
    val expected: String,
    val askAfter: String? = null,
)

/** Entry of `outcomes.json` (05 section 7.2). */
@Serializable
data class OutcomeDefinition(
    val id: String,
    val label: String,
    val expectable: Boolean,
    val noteRequired: Boolean = false,
)

/** A number, or a parameter reference written as `"${param_id}"`. */
@Serializable(with = IntOrParamSerializer::class)
sealed interface IntOrParam {
    data class Value(val value: Long) : IntOrParam

    data class Ref(val paramId: String) : IntOrParam

    companion object {
        private val REF = Regex("""^\$\{([A-Za-z0-9_]+)\}$""")

        fun parse(text: String): Ref? = REF.matchEntire(text)?.let { Ref(it.groupValues[1]) }
    }
}

internal object IntOrParamSerializer : KSerializer<IntOrParam> {
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun deserialize(decoder: Decoder): IntOrParam {
        val element = (decoder as JsonDecoder).decodeJsonElement()
        val primitive = element as? JsonPrimitive ?: throw IllegalArgumentException("Expected a number or \"\${param}\", got $element")
        if (primitive.isString) {
            return IntOrParam.parse(primitive.content)
                ?: throw IllegalArgumentException("Expected a number or \"\${param}\", got \"${primitive.content}\"")
        }
        return IntOrParam.Value(primitive.longOrNull ?: throw IllegalArgumentException("Expected a whole number, got $primitive"))
    }

    override fun serialize(encoder: Encoder, value: IntOrParam) {
        val element = when (value) {
            is IntOrParam.Value -> JsonPrimitive(value.value)
            is IntOrParam.Ref -> JsonPrimitive("\${${value.paramId}}")
        }
        (encoder as JsonEncoder).encodeJsonElement(element)
    }
}

/** `"9000"` or `["9000", "61XX"]`. */
internal object StringOrListSerializer : KSerializer<List<String>> {
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun deserialize(decoder: Decoder): List<String> =
        when (val element = (decoder as JsonDecoder).decodeJsonElement()) {
            is JsonPrimitive -> listOf(element.content)
            is JsonArray -> element.map { (it as JsonPrimitive).content }
            else -> throw IllegalArgumentException("Expected a string or a list of strings")
        }

    override fun serialize(encoder: Encoder, value: List<String>) {
        val element = if (value.size == 1) JsonPrimitive(value.single()) else JsonArray(value.map { JsonPrimitive(it) })
        (encoder as JsonEncoder).encodeJsonElement(element)
    }
}
