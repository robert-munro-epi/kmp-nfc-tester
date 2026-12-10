"""Generates core-emv golden fixtures from the Python reference (python_app/NfcPaymentTesterApp/acr_tester/emv.py).

Run from the repo root: python3 tools/golden/generate_emv_golden.py
Writes core/emv/src/commonTest/kotlin/com/epi/nfctester/emv/GoldenEmv.kt. Inputs are taken from the Python reports.
Clock and random are fixed so the Kotlin side can reproduce the bytes.
"""
import datetime as real_datetime
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "python_app" / "NfcPaymentTesterApp"))
from acr_tester import emv  # noqa: E402

FIXED_NOW = real_datetime.datetime(2026, 12, 10, 14, 35, 7)
FIXED_RANDOM = bytes.fromhex("11223344")


class FixedDatetime(real_datetime.datetime):
    @classmethod
    def now(cls, tz=None):
        return FIXED_NOW


emv.datetime = FixedDatetime
emv.os.urandom = lambda n: FIXED_RANDOM[:n]

PPSE = bytes.fromhex("6F5184 0E325041592E5359532E4444463031A53FBF0C3C611F4F07A0000000426010500243428701019F2A01029F0A080001050100000000 61194F07A0000000031010870102500B56697361204372656469 74".replace(" ", ""))
SELECT_AID = bytes.fromhex("6F548407A0000000426010A54950024342870101 9F38149F02065F2A029F1A029F35019C019F4E149F1502 5F2D066672656E65739F1101019F12024342BF0C16DF2004000000 11DF6101049F0A080001050100000000".replace(" ", ""))
GPO_RESPONSE = bytes.fromhex("7711820 20B809408100101011802040 0C50100".replace(" ", ""))
RECORD_1 = bytes.fromhex(
    "70819957135607149756981792D29122210000000000000F9F6E0B0250000030311014000000"
    "5F24032912315F25032612095A0856071497569817925F3401009F0702FF008C219F02069F0306"
    "9F1A0295055F2A029A039C019F37049F35019F34039F21039F4E149F0D05046060000 09F0E05B010000000"
    "9F0F0504606000005F280202508E0C000000000000000042011F039F4A01829F08020042".replace(" ", ""))
PDOL = bytes.fromhex("9F02065F2A029F1A029F35019C019F4E149F1502")
CDOL1 = bytes.fromhex("9F02069F03069F1A0295055F2A029A039C019F37049F35019F34039F21039F4E14")
AFL = bytes.fromhex("1001010018020400")
GAC_FORMAT2_AAC = bytes.fromhex("77209F2701009F360200019F2608A1A2A3A4A5A6A7A89F1003010203DF4B03000100")
GAC_FORMAT2_ARQC_FLAGS = bytes.fromhex("770F9F2701809F36020002DF4B03000900")
GAC_FORMAT1 = bytes.fromhex("800D40000301020304050607080910")


def h(b):
    return b.hex().upper() if b is not None else None


def kt(value):
    if value is None:
        return "null"
    if isinstance(value, bool):
        return "true" if value else "false"
    if isinstance(value, int):
        return str(value)
    if isinstance(value, str):
        return '"' + value + '"'
    if isinstance(value, list) and not value:
        return "emptyList<String>()"
    if isinstance(value, list):
        return "listOf(" + ", ".join(kt(v) for v in value) + ")"
    raise TypeError(value)


state = emv.CardState()
state.absorb(emv.PPSE_NAME and bytes.fromhex("00A404000E325041592E5359532E444446303100"), PPSE, 0x9000)
state.absorb(bytes.fromhex("00A4040007A000000042601000"), SELECT_AID, 0x9000)
state.absorb(bytes.fromhex("80A8000002830000"), GPO_RESPONSE, 0x9000)
state.absorb(bytes.fromhex("00B2011400"), RECORD_1, 0x9000)

pdol_data = emv.build_dol_data(PDOL)
cdol_data = emv.build_dol_data(CDOL1)
values = {
    "ppse": h(PPSE),
    "selectAid": h(SELECT_AID),
    "gpoResponse": h(GPO_RESPONSE),
    "record1": h(RECORD_1),
    "pdol": h(PDOL),
    "cdol1": h(CDOL1),
    "afl": h(AFL),
    "gacFormat2Aac": h(GAC_FORMAT2_AAC),
    "gacFormat2ArqcFlags": h(GAC_FORMAT2_ARQC_FLAGS),
    "gacFormat1": h(GAC_FORMAT1),
    "pdolEntries": [f"{t:X}:{l}" for t, l in emv.parse_dol(PDOL)],
    "cdol1Length": emv.dol_length(CDOL1),
    "pdolData": h(pdol_data),
    "cdol1Data": h(cdol_data),
    "cdol1DataAmount150000": h(emv.build_dol_data(CDOL1, {0x9F02: bytes.fromhex("000000150000")})),
    "gpoApdu": h(emv.gpo_apdu(pdol_data)),
    "generateAcApdu": h(emv.generate_ac_apdu(cdol_data)),
    "ppseAids": [f"{h(a)}:{p}" for a, p in emv.parse_aids_from_ppse(PPSE)],
    "chosenAid": h(emv.choose_aid(emv.parse_aids_from_ppse(PPSE))),
    "chosenAidNoCb": h(emv.choose_aid([(bytes.fromhex("A0000000041010"), 3), (bytes.fromhex("A0000000031010"), 1), (bytes.fromhex("A0000000043060"), 99)])),
    "aflReadRecords": [h(emv.read_record_apdu(s, r)) for s, r in emv.parse_afl(AFL)],
    "gacFormat2AacType": emv.parse_generate_ac(GAC_FORMAT2_AAC)[0],
    "gacFormat2AacChvs": h(emv.parse_generate_ac(GAC_FORMAT2_AAC)[1]),
    "gacFormat2AacFlags": emv.chvs_flags(emv.parse_generate_ac(GAC_FORMAT2_AAC)[1]),
    "gacFormat2ArqcFlagsType": emv.parse_generate_ac(GAC_FORMAT2_ARQC_FLAGS)[0],
    "gacFormat2ArqcFlagsFlags": emv.chvs_flags(emv.parse_generate_ac(GAC_FORMAT2_ARQC_FLAGS)[1]),
    "gacFormat1Type": emv.parse_generate_ac(GAC_FORMAT1)[0],
    "stateAids": [f"{h(a)}:{p}" for a, p in state.aids],
    "statePdol": h(state.pdol),
    "stateAfl": h(state.afl),
    "stateCdol1": h(state.cdol1),
    "stateCryptogramInGpo": state.cryptogram_in_gpo,
    "record1Tags": [f"{t:X}" for t, _ in emv.parse_tlv(emv.find_first(RECORD_1, 0x70))],
}

lines = [
    "// Generated by tools/golden/generate_emv_golden.py from the Python reference. Do not edit.",
    "package com.epi.nfctester.emv",
    "",
    "/** Python `emv.py` outputs for fixed clock 2026-12-10 14:35:07 and random 11223344. */",
    "object GoldenEmv {",
]
for key, value in values.items():
    lines.append(f"    val {key} = {kt(value)}")
lines.append("}")
out = ROOT / "core/emv/src/commonTest/kotlin/com/epi/nfctester/emv/GoldenEmv.kt"
out.write_text("\n".join(lines) + "\n")
print(f"Wrote {out}")
