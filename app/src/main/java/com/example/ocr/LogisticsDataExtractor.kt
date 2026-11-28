package com.example.ocr

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern
import kotlin.math.abs

data class ExtractedShipment(
    val serialNumber: String,
    val awbNumber: String,
    val courierPartner: String,
    val consigneeName: String,
    val consigneePhone: String,
    val addressLine: String,
    val city: String,
    val state: String,
    val pincode: String,
    val country: String,
    val shipperName: String,
    val referenceNumber: String,
    val weight: String,
    val rawText: String,
    val detectedLines: List<String>,
    val structuredLines: List<OcrDetectedLine> = emptyList()
)

object LogisticsDataExtractor {

    private val COURIER_PATTERNS = listOf(
        "Delhivery" to Pattern.compile("(?i)\\b(delhivery)\\b"),
        "Blue Dart" to Pattern.compile("(?i)\\b(blue\\s*dart|bluedart)\\b"),
        "DTDC" to Pattern.compile("(?i)\\b(dtdc)\\b"),
        "India Post / Speed Post" to Pattern.compile("(?i)\\b(speed\\s*post|india\\s*post|indiapost|bnpl\\s*no)\\b"),
        "FedEx" to Pattern.compile("(?i)\\b(fedex|federal\\s*express)\\b"),
        "DHL" to Pattern.compile("(?i)\\b(dhl|dhl\\s*express)\\b"),
        "Ekart Logistics" to Pattern.compile("(?i)\\b(ekart|fmpc)\\b"),
        "Shadowfax" to Pattern.compile("(?i)\\b(shadowfax|sfx)\\b"),
        "Xpressbees" to Pattern.compile("(?i)\\b(xpressbees)\\b"),
        "Ecom Express" to Pattern.compile("(?i)\\b(ecom\\s*express)\\b"),
        "Amazon Shipping" to Pattern.compile("(?i)\\b(amazon\\s*shipping|ats)\\b"),
        "UPS" to Pattern.compile("(?i)\\b(ups|united\\s*parcel)\\b")
    )

    private val INDIAN_STATES = listOf(
        "Andhra Pradesh", "Arunachal Pradesh", "Assam", "Bihar", "Chhattisgarh",
        "Goa", "Gujarat", "Haryana", "Himachal Pradesh", "Jharkhand",
        "Karnataka", "Kerala", "Madhya Pradesh", "Maharashtra", "Manipur",
        "Meghalaya", "Mizoram", "Nagaland", "Odisha", "Punjab",
        "Rajasthan", "Sikkim", "Tamil Nadu", "Telangana", "Tripura",
        "Uttar Pradesh", "Uttarakhand", "West Bengal", "Delhi", "Chandigarh",
        "Puducherry", "Jammu and Kashmir", "Ladakh"
    )

    private val INDIAN_CITIES = listOf(
        "Mumbai", "Navi Mumbai", "Thane", "Delhi", "New Delhi", "Bengaluru", "Bangalore",
        "Hyderabad", "Ahmedabad", "Chennai", "Kolkata", "Surat", "Pune", "Jaipur",
        "Lucknow", "Kanpur", "Nagpur", "Indore", "Bhopal", "Visakhapatnam",
        "Pimpri-Chinchwad", "Patna", "Vadodara", "Ghaziabad", "Ludhiana", "Agra",
        "Nashik", "Faridabad", "Meerut", "Rajkot", "Kalyan", "Varanasi", "Srinagar",
        "Aurangabad", "Dhanbad", "Amritsar", "Allahabad", "Prayagraj", "Ranchi",
        "Howrah", "Coimbatore", "Jabalpur", "Gwalior", "Vijayawada", "Jodhpur",
        "Madurai", "Raipur", "Kota", "Guwahati", "Chandigarh", "Solapur", "Hubli",
        "Dharwad", "Bareilly", "Mysuru", "Mysore", "Tiruchirappalli", "Salem",
        "Aligarh", "Gurgaon", "Gurugram", "Noida", "Kochi", "Ernakulam",
        "Trivandrum", "Thiruvananthapuram", "Dehradun", "Bhubaneswar", "Mangaluru",
        "Mangalore", "Cuttack", "Udaipur", "Jammu", "Panaji"
    )

    private val NOTICE_AND_POSTAL_HEADER_KEYWORDS = listOf(
        "lok adalat", "legal notice", "notice", "summons", "arbitration",
        "bnpl no", "bnpl", "india post", "speed post", "book post",
        "registered post", "regd post", "without prejudice", "confidential",
        "urgent", "air mail", "surface mail", "delhivery surface",
        "blue dart courier", "blue dart express", "dtdc plus"
    )

    private val ADDRESS_START_KEYWORDS = listOf(
        "flat", "flr", "floor", "bldg", "building", "plot", "house", "h.no",
        "shop", "office", "unit", "wing", "tower", "block", "sector", "sec",
        "chsl", "chs", "society", "apt", "apartment", "enclave", "park",
        "nagar", "colony", "road", "rd", "street", "st", "marg", "lane",
        "cross", "main", "layout", "phase", "industrial", "estate", "midc",
        "opp", "near", "behind", "beside", "c/o", "care of", "s/o", "d/o", "w/o"
    )

    private val CORPORATE_NAME_INDICATORS = listOf(
        "enterprises", "enterprise", "traders", "trading", "pvt", "ltd",
        "limited", "llp", "corp", "corporation", "industries", "agency",
        "agencies", "associates", "solutions", "services", "logistics",
        "exports", "imports", "brothers", "sons", "co.", "company",
        "distributor", "distributors", "retailers", "electronics",
        "medical", "pharma", "motors", "auto", "jewellers", "textiles",
        "garments", "consultants", "foundation", "trust", "bank", "m/s"
    )

    fun extract(
        rawText: String,
        fallbackSerialIndex: Int = 1,
        structuredLines: List<OcrDetectedLine> = emptyList(),
        templateConfig: OcrTemplateConfig? = null
    ): ExtractedShipment {
        val rawLines = if (structuredLines.isNotEmpty()) {
            structuredLines.map { it.text.trim() }.filter { it.isNotEmpty() }
        } else {
            rawText.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        }

        val initialDetected = if (structuredLines.isNotEmpty()) {
            structuredLines
        } else {
            rawLines.mapIndexed { idx, txt ->
                val step = 1f / (rawLines.size.coerceAtLeast(1))
                OcrDetectedLine(
                    index = idx,
                    text = txt,
                    leftRatio = 0.05f,
                    topRatio = idx * step,
                    rightRatio = 0.95f,
                    bottomRatio = ((idx + 1) * step).coerceAtMost(1f)
                )
            }
        }

        val taggedLines = suggestRolesForLines(initialDetected, templateConfig)
        return extractFromAssignedLines(
            lines = taggedLines,
            rawText = rawText,
            fallbackSerialIndex = fallbackSerialIndex,
            templateConfig = templateConfig
        )
    }

    /**
     * Assigns smart suggested roles to every detected OCR line, honoring any saved user template rules
     * as well as India Post / block-address heuristics.
     */
    fun suggestRolesForLines(
        lines: List<OcrDetectedLine>,
        templateConfig: OcrTemplateConfig? = null
    ): List<OcrDetectedLine> {
        if (lines.isEmpty()) return emptyList()

        val ignoreHeaders = templateConfig?.ignoreNoticeHeaders ?: true
        val ignoreFooter = templateConfig?.ignoreSenderFooter ?: true
        val customIgnored = templateConfig?.customIgnoredPhrases ?: emptySet()

        // Step 1: Identify sender footer lines if present
        val footerIndices = if (ignoreFooter) detectSenderFooterLineIndices(lines) else emptySet()

        // Step 2: Identify main address start line index
        val firstAddressIdx = lines.indexOfFirst { line ->
            line.index !in footerIndices &&
                !isNoticeOrPostalHeader(line.text) &&
                !isBarcodeLine(line.text) &&
                !isPurePhoneLine(line.text) &&
                isAddressContentLine(line.text)
        }

        var nameAssigned = false

        val suggested = lines.mapIndexed { idx, line ->
            val text = line.text.trim()
            val lower = text.lowercase(Locale.US)

            // 1. Check custom ignored phrases from saved template
            val matchesCustomIgnored = customIgnored.any { phrase ->
                phrase.length >= 3 && lower.contains(phrase.lowercase(Locale.US))
            }

            val role = when {
                matchesCustomIgnored -> OcrFieldRole.IGNORE
                idx in footerIndices -> OcrFieldRole.IGNORE
                ignoreHeaders && isNoticeOrPostalHeader(text) -> OcrFieldRole.IGNORE
                isBarcodeLine(text) || hasLabeledAwb(text) -> OcrFieldRole.AWB_NUMBER
                isPurePhoneLine(text) || hasLabeledPhone(text) -> OcrFieldRole.PHONE
                hasExplicitNamePrefix(text) -> {
                    nameAssigned = true
                    OcrFieldRole.CONSIGNEE_NAME
                }
                isCourierHeaderOnly(text) -> OcrFieldRole.COURIER_PARTNER
                isReferenceLine(text) && (!ignoreHeaders || !lower.contains("bnpl")) -> OcrFieldRole.REFERENCE_NUMBER
                isCityStatePinLine(text) -> OcrFieldRole.CITY_STATE_PIN
                // If this line is right above the first address line (or first non-header line before address)
                !nameAssigned && isCandidateRecipientNameLine(text, idx, firstAddressIdx) -> {
                    nameAssigned = true
                    OcrFieldRole.CONSIGNEE_NAME
                }
                isAddressContentLine(text) -> OcrFieldRole.ADDRESS_LINE
                else -> OcrFieldRole.ADDRESS_LINE
            }

            line.copy(index = idx, assignedRole = role)
        }.toMutableList()

        // Second pass: if no CONSIGNEE_NAME was assigned yet, check if the line immediately preceding
        // the first ADDRESS_LINE / CITY_STATE_PIN is a valid name candidate
        if (suggested.none { it.assignedRole == OcrFieldRole.CONSIGNEE_NAME }) {
            val firstAddr = suggested.indexOfFirst {
                it.assignedRole == OcrFieldRole.ADDRESS_LINE || it.assignedRole == OcrFieldRole.CITY_STATE_PIN
            }
            if (firstAddr > 0) {
                for (candidateIdx in (firstAddr - 1) downTo 0) {
                    val candidateText = suggested[candidateIdx].text
                    if (candidateIdx !in footerIndices &&
                        !isNoticeOrPostalHeader(candidateText) &&
                        !isBarcodeLine(candidateText) &&
                        !isPurePhoneLine(candidateText) &&
                        candidateText.any { it.isLetter() }
                    ) {
                        suggested[candidateIdx] = suggested[candidateIdx].copy(
                            assignedRole = OcrFieldRole.CONSIGNEE_NAME
                        )
                        break
                    }
                }
            }
        }

        // Step 3: If user has an active saved template in Settings, apply saved line/area rules
        if (templateConfig != null && templateConfig.isTemplateActive && templateConfig.rules.isNotEmpty()) {
            applyUserTemplateRules(suggested, templateConfig)
        }

        return suggested
    }

    private fun applyUserTemplateRules(
        lines: MutableList<OcrDetectedLine>,
        config: OcrTemplateConfig
    ) {
        // Match user's saved rules by line content pattern or relative line position / spatial zone
        for (rule in config.rules) {
            when (rule.role) {
                OcrFieldRole.IGNORE -> {
                    // Any line closely matching an ignored rule's text or spatial footer/header zone
                    val ruleSampleLower = rule.sampleText.lowercase(Locale.US).trim()
                    lines.forEachIndexed { idx, line ->
                        val lineLower = line.text.lowercase(Locale.US).trim()
                        val textMatches = (ruleSampleLower.length >= 4 &&
                            (lineLower.contains(ruleSampleLower.take(10)) ||
                                ruleSampleLower.contains(lineLower.take(10))))
                        if (textMatches) {
                            lines[idx] = line.copy(assignedRole = OcrFieldRole.IGNORE)
                        }
                    }
                }
                OcrFieldRole.CONSIGNEE_NAME -> {
                    // If heuristic hasn't found a clear name or if user mapped a specific line index / vertical zone
                    val targetIdx = findBestMatchingLineForRule(lines, rule)
                    if (targetIdx != null) {
                        val candidate = lines[targetIdx]
                        if (!isBarcodeLine(candidate.text) && !isPurePhoneLine(candidate.text)) {
                            // Clear previous name if user explicitly overrides
                            lines.forEachIndexed { i, l ->
                                if (l.assignedRole == OcrFieldRole.CONSIGNEE_NAME && i != targetIdx) {
                                    lines[i] = l.copy(assignedRole = OcrFieldRole.ADDRESS_LINE)
                                }
                            }
                            lines[targetIdx] = candidate.copy(assignedRole = OcrFieldRole.CONSIGNEE_NAME)
                        }
                    }
                }
                else -> {
                    // For explicit line index match when line counts are similar
                    if (lines.size == config.rules.size && rule.lineIndex in lines.indices) {
                        val current = lines[rule.lineIndex]
                        // Only override if the line doesn't strongly contradict (e.g. don't turn a phone number into name)
                        if (rule.role == OcrFieldRole.ADDRESS_LINE &&
                            current.assignedRole != OcrFieldRole.AWB_NUMBER &&
                            current.assignedRole != OcrFieldRole.PHONE
                        ) {
                            lines[rule.lineIndex] = current.copy(assignedRole = rule.role)
                        }
                    }
                }
            }
        }
    }

    private fun findBestMatchingLineForRule(
        lines: List<OcrDetectedLine>,
        rule: OcrTemplateRule
    ): Int? {
        if (lines.isEmpty()) return null
        // 1. If line count is close, check same index if it looks plausible as a name
        if (rule.lineIndex in lines.indices) {
            val atIndex = lines[rule.lineIndex]
            if (!isNoticeOrPostalHeader(atIndex.text) &&
                !isBarcodeLine(atIndex.text) &&
                !isPurePhoneLine(atIndex.text) &&
                !isAddressContentLine(atIndex.text)
            ) {
                return rule.lineIndex
            }
        }
        // 2. Match by vertical center proximity (topRatio..bottomRatio)
        val ruleCenterY = (rule.topRatio + rule.bottomRatio) / 2f
        val closest = lines.withIndex()
            .filter { (_, line) ->
                line.assignedRole != OcrFieldRole.IGNORE &&
                    !isNoticeOrPostalHeader(line.text) &&
                    !isBarcodeLine(line.text) &&
                    !isPurePhoneLine(line.text) &&
                    !isAddressContentLine(line.text)
            }
            .minByOrNull { (_, line) ->
                val centerY = (line.topRatio + line.bottomRatio) / 2f
                abs(centerY - ruleCenterY)
            }
        return closest?.index
    }

    /**
     * Extracts structured shipment fields directly from the role-assigned lines (used both by live scans
     * and by the interactive Settings Template Trainer preview).
     */
    fun extractFromAssignedLines(
        lines: List<OcrDetectedLine>,
        rawText: String = lines.joinToString("\n") { it.text },
        fallbackSerialIndex: Int = 1,
        templateConfig: OcrTemplateConfig? = null
    ): ExtractedShipment {
        val activeLines = lines.filter { it.assignedRole != OcrFieldRole.IGNORE }
        val activeText = activeLines.joinToString("\n") { it.text }
        val activeStrings = activeLines.map { it.text }

        // 1. Courier Partner
        val courierLinesText = activeLines
            .filter { it.assignedRole == OcrFieldRole.COURIER_PARTNER }
            .joinToString(" ") { it.text }
        var courier = when {
            !templateConfig?.defaultCourier.isNullOrBlank() -> templateConfig!!.defaultCourier
            courierLinesText.isNotBlank() -> detectCourier(courierLinesText).takeIf { it != "Generic Courier" } ?: courierLinesText.trim()
            else -> detectCourier(rawText)
        }

        // 2. AWB / Barcode (prioritize lines marked AWB_NUMBER, then activeText, then rawText)
        val awbLineText = activeLines
            .filter { it.assignedRole == OcrFieldRole.AWB_NUMBER }
            .joinToString("\n") { it.text }
        var awb = if (awbLineText.isNotBlank()) {
            extractAwb(awbLineText, listOf(awbLineText)).ifEmpty { extractAwb(activeText, activeStrings) }
        } else {
            extractAwb(activeText, activeStrings).ifEmpty { extractAwb(rawText, lines.map { it.text }) }
        }

        if (courier == "Generic Courier" || courier == "Standard Courier") {
            val inferred = inferCourierFromAwb(awb)
            if (inferred != "Standard Courier") {
                courier = inferred
            }
        }

        // 3. Consignee Name
        val explicitNameLines = activeLines.filter { it.assignedRole == OcrFieldRole.CONSIGNEE_NAME }
        val consigneeName = if (explicitNameLines.isNotEmpty()) {
            cleanName(explicitNameLines.first().text)
        } else {
            extractConsigneeName(activeStrings)
        }

        // 4. Phone Number
        val phoneLinesText = activeLines
            .filter { it.assignedRole == OcrFieldRole.PHONE }
            .joinToString("\n") { it.text }
        val phone = if (phoneLinesText.isNotBlank()) {
            extractPhone(phoneLinesText, listOf(phoneLinesText)).ifEmpty { extractPhone(activeText, activeStrings) }
        } else {
            extractPhone(activeText, activeStrings)
        }

        // 5. PIN Code, City, State (from non-ignored lines so sender footer PIN 400088 is ignored!)
        val cityStatePinText = activeLines
            .filter { it.assignedRole == OcrFieldRole.CITY_STATE_PIN || it.assignedRole == OcrFieldRole.ADDRESS_LINE }
            .joinToString("\n") { it.text }
            .ifEmpty { activeText }

        val pincode = extractPincode(cityStatePinText, activeStrings)
        val state = extractState(cityStatePinText).ifEmpty { extractState(activeText) }
        val city = extractCity(cityStatePinText, state).ifEmpty { extractCity(activeText, state) }

        // 6. Delivery Address
        val addressCandidateLines = activeLines.filter {
            it.assignedRole == OcrFieldRole.ADDRESS_LINE || it.assignedRole == OcrFieldRole.CITY_STATE_PIN
        }.map { it.text }

        val address = buildCleanAddress(
            addressLines = addressCandidateLines,
            allActiveLines = activeStrings,
            consigneeName = consigneeName,
            city = city,
            state = state,
            pincode = pincode
        )

        // 7. Reference No & Weight
        val ignoreHeaders = templateConfig?.ignoreNoticeHeaders ?: true
        val refLinesText = activeLines
            .filter { it.assignedRole == OcrFieldRole.REFERENCE_NUMBER }
            .joinToString("\n") { it.text }
        val refNo = if (refLinesText.isNotBlank()) {
            extractReference(refLinesText, ignoreHeaders).ifEmpty { cleanReferenceLine(refLinesText, ignoreHeaders) }
        } else {
            extractReference(activeText, ignoreHeaders)
        }

        val weight = extractWeight(activeText, activeStrings)
        val shipperName = if (templateConfig?.ignoreSenderFooter == false) {
            extractShipperName(lines.map { it.text })
        } else {
            ""
        }

        val datePrefix = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val serialNumber = "SN-$datePrefix-%03d".format(fallbackSerialIndex)

        return ExtractedShipment(
            serialNumber = serialNumber,
            awbNumber = awb,
            courierPartner = courier,
            consigneeName = consigneeName,
            consigneePhone = phone,
            addressLine = address,
            city = city,
            state = state,
            pincode = pincode,
            country = "India",
            shipperName = shipperName,
            referenceNumber = refNo,
            weight = weight,
            rawText = rawText,
            detectedLines = lines.map { it.text },
            structuredLines = lines
        )
    }

    /**
     * Scores an extraction result to help Multi-Orientation OCR choose the right-side-up rotation (0°, 90°, 270°, 180°).
     */
    fun scoreExtractionQuality(shipment: ExtractedShipment): Int {
        var score = 0
        if (shipment.awbNumber.length >= 8) score += 35
        if (shipment.consigneePhone.length == 10) score += 30
        if (shipment.pincode.length == 6) score += 25
        if (shipment.city.isNotEmpty()) score += 15
        if (shipment.state.isNotEmpty()) score += 15
        if (shipment.consigneeName.isNotEmpty() && shipment.consigneeName != "Valued Customer") score += 25
        if (shipment.addressLine.length > 12 && shipment.addressLine != "Local Delivery Address") score += 20
        score += (shipment.detectedLines.count { it.length >= 4 } * 2).coerceAtMost(20)
        return score
    }

    private fun detectSenderFooterLineIndices(lines: List<OcrDetectedLine>): Set<Int> {
        val footerIndices = mutableSetOf<Int>()
        if (lines.size <= 2) return footerIndices

        // Find if there is a main recipient block with a PIN code or Phone number
        val pinLines = lines.filter { extractPincode(it.text, listOf(it.text)).isNotEmpty() }
        val phoneLineIdx = lines.indexOfFirst { isPurePhoneLine(it.text) || hasLabeledPhone(it.text) }

        lines.forEachIndexed { idx, line ->
            val text = line.text.trim()
            val lower = text.lowercase(Locale.US)

            // 1. Explicit sender / return line prefixes
            if (lower.startsWith("from:") ||
                lower.startsWith("return to") ||
                lower.startsWith("if undelivered") ||
                lower.startsWith("sender:") ||
                lower.startsWith("regd. office") ||
                lower.startsWith("registered office")
            ) {
                footerIndices.add(idx)
            }

            // 2. Truncated edge return lines starting with comma or "Pin :" at the bottom/side edge
            // e.g. ",Sion-Trombay Road, Deonar, Mumbai Pin : 400088 Maharashtra"
            val hasLabeledPin = Pattern.compile("(?i)\\bpin\\s*[:.-]\\s*[1-9]\\d{5}\\b").matcher(text).find()
            if (text.startsWith(",") && hasLabeledPin) {
                footerIndices.add(idx)
            }

            // 3. If there are 2+ PIN code lines on the envelope and this line comes AFTER the phone line
            // or is the last line with "Pin :" while an earlier line already had a 6-digit PIN in the recipient block
            if (pinLines.size >= 2 && idx == pinLines.last().index) {
                val earlierPinIdx = pinLines.first().index
                if ((phoneLineIdx in earlierPinIdx until idx) || hasLabeledPin) {
                    footerIndices.add(idx)
                }
            }
        }
        return footerIndices
    }

    fun isNoticeOrPostalHeader(line: String): Boolean {
        val clean = line.trim()
        val lower = clean.lowercase(Locale.US)
        if (NOTICE_AND_POSTAL_HEADER_KEYWORDS.any { lower.contains(it) }) {
            return true
        }
        // Check for Month + Year header line like "Notice December 2026"
        val monthYearNotice = Pattern.compile(
            "(?i)\\b(notice|adalat|circular|dispatch|manifest)\\b.*\\b(202\\d)\\b"
        )
        if (monthYearNotice.matcher(clean).find()) return true

        // Standalone INDIA POST with numeric code e.g. "INDIA POST 130"
        if (lower.startsWith("india post") || lower.startsWith("bnpl")) return true

        return false
    }

    private fun isBarcodeLine(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.startsWith("*") && trimmed.endsWith("*") && trimmed.count { it.isDigit() } >= 5) {
            return true
        }
        return extractSpacedIndiaPostAwb(trimmed).isNotEmpty()
    }

    private fun hasLabeledAwb(line: String): Boolean {
        return Pattern.compile(
            "(?i)\\b(?:AWB|TRACKING|TRACK\\s*NO|WAYBILL|CN\\s*NO|CONSIGNMENT|ARTICLE\\s*NO|LR\\s*NO|POD)\\b"
        ).matcher(line).find()
    }

    private fun isPurePhoneLine(line: String): Boolean {
        val cleaned = line.replace("[\\s,.;:/\\-+()A-Za-z]".toRegex(), "")
        if (cleaned.length < 10) return false
        val hasPhone = extractPhone(line, listOf(line)).isNotEmpty()
        val letterCount = line.count { it.isLetter() }
        return hasPhone && letterCount <= 6
    }

    private fun hasLabeledPhone(line: String): Boolean {
        return Pattern.compile("(?i)^(?:PH|PHONE|TEL|MOBILE|MOB|CONTACT|CELL)\\b").matcher(line.trim()).find() &&
            extractPhone(line, listOf(line)).isNotEmpty()
    }

    private fun hasExplicitNamePrefix(line: String): Boolean {
        val lower = line.trim().lowercase(Locale.US)
        return (lower.startsWith("to:") ||
            lower.startsWith("ship to:") ||
            lower.startsWith("deliver to:") ||
            lower.startsWith("consignee:") ||
            lower.startsWith("name:")) &&
            line.substringAfter(":").trim().length > 2
    }

    private fun isCourierHeaderOnly(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.length > 28) return false
        return detectCourier(trimmed) != "Generic Courier" &&
            !isBarcodeLine(trimmed) &&
            extractPincode(trimmed, listOf(trimmed)).isEmpty()
    }

    private fun isReferenceLine(line: String): Boolean {
        return Pattern.compile(
            "(?i)^(?:ORDER\\s*ID|ORDER\\s*NO|ORDER#|REF\\s*NO|REF#|INVOICE|INV\\s*NO|PO\\s*NO)[\\s.:#-]+"
        ).matcher(line.trim()).find()
    }

    private fun isCityStatePinLine(line: String): Boolean {
        val hasPin = extractPincode(line, listOf(line)).isNotEmpty()
        val hasState = extractState(line).isNotEmpty()
        val hasCity = extractCity(line, "").isNotEmpty()
        return (hasPin && (hasState || hasCity)) || (hasCity && hasState)
    }

    private fun isAddressContentLine(line: String): Boolean {
        val lower = line.lowercase(Locale.US)
        if (isCityStatePinLine(line)) return true
        return ADDRESS_START_KEYWORDS.any { kw ->
            Pattern.compile("\\b" + Pattern.quote(kw) + "\\b", Pattern.CASE_INSENSITIVE).matcher(lower).find()
        }
    }

    private fun isCandidateRecipientNameLine(
        line: String,
        lineIdx: Int,
        firstAddressIdx: Int
    ): Boolean {
        val cleaned = cleanName(line)
        if (cleaned.length < 3 || cleaned.length > 48) return false
        if (isNoticeOrPostalHeader(cleaned)) return false
        if (isBarcodeLine(cleaned) || isPurePhoneLine(cleaned) || isCityStatePinLine(cleaned)) return false
        if (isAddressContentLine(cleaned)) return false

        // Must not have more than 2 digits (corporate names rarely have digits, addresses/barcodes do)
        if (cleaned.count { it.isDigit() } > 2) return false

        // Strong positive signal 1: Has corporate name indicator like "SHARADA ENTERPRISES"
        val lower = cleaned.lowercase(Locale.US)
        if (CORPORATE_NAME_INDICATORS.any { lower.contains(it) }) {
            return true
        }

        // Strong positive signal 2: Immediately precedes the first address line
        if (firstAddressIdx > 0 && lineIdx == firstAddressIdx - 1) {
            return true
        }

        // Strong positive signal 3: Looks like a proper personal or business name (1..5 words, letters)
        return isLikelyName(cleaned)
    }

    private fun detectCourier(text: String): String {
        for ((name, pattern) in COURIER_PATTERNS) {
            if (pattern.matcher(text).find()) {
                return name
            }
        }
        return "Generic Courier"
    }

    private fun inferCourierFromAwb(awb: String): String {
        val cleanAwb = awb.replace("[\\s-]".toRegex(), "").uppercase(Locale.US)
        return when {
            cleanAwb.matches("^[A-Z]{2}\\d{9}IN$".toRegex()) -> "India Post / Speed Post"
            cleanAwb.startsWith("FMPC") || cleanAwb.startsWith("FMPP") -> "Ekart Logistics"
            cleanAwb.startsWith("1Z") && cleanAwb.length == 18 -> "UPS"
            cleanAwb.matches("^[BDKPZ]\\d{8,9}$".toRegex()) -> "DTDC"
            cleanAwb.matches("^\\d{12}$|^\\d{14}$".toRegex()) -> "Delhivery"
            cleanAwb.matches("^\\d{11}$".toRegex()) -> "Blue Dart"
            else -> "Standard Courier"
        }
    }

    /**
     * Extracts spaced or asterisk-wrapped India Post S10 barcodes like:
     * "* J N 9 2 7 5 2 6 6 1 1 I N *" -> "JN927526611IN"
     */
    private fun extractSpacedIndiaPostAwb(text: String): String {
        // Match 2 letters, 9 digits (allowing common OCR digit lookalikes O, I, l, S), and "IN" with optional spaces/asterisks
        val spacedRegex = Pattern.compile(
            "(?i)\\*?\\s*([A-Z])\\s*([A-Z])\\s*([0-9OIlS]{1})\\s*([0-9OIlS]{1})\\s*([0-9OIlS]{1})\\s*([0-9OIlS]{1})\\s*([0-9OIlS]{1})\\s*([0-9OIlS]{1})\\s*([0-9OIlS]{1})\\s*([0-9OIlS]{1})\\s*([0-9OIlS]{1})\\s*I\\s*N\\s*\\*?"
        )
        val matcher = spacedRegex.matcher(text)
        if (matcher.find()) {
            val prefix = (matcher.group(1) ?: "") + (matcher.group(2) ?: "")
            val digitsBuilder = StringBuilder()
            for (g in 3..11) {
                val ch = matcher.group(g)?.firstOrNull() ?: '0'
                val normalizedDigit = when (ch) {
                    'O', 'o' -> '0'
                    'I', 'i', 'l', 'L' -> '1'
                    'S', 's' -> '5'
                    else -> ch
                }
                digitsBuilder.append(normalizedDigit)
            }
            val result = "${prefix.uppercase(Locale.US)}$digitsBuilder" + "IN"
            if (result.matches("^[A-Z]{2}\\d{9}IN$".toRegex())) {
                return result
            }
        }
        return ""
    }

    private fun extractAwb(text: String, lines: List<String>): String {
        // 1. Check spaced / asterisk India Post barcode first (e.g. "* J N 9 2 7 5 2 6 6 1 1 I N *")
        for (line in lines) {
            val spacedMatch = extractSpacedIndiaPostAwb(line)
            if (spacedMatch.isNotEmpty()) return spacedMatch
        }
        val fullSpacedMatch = extractSpacedIndiaPostAwb(text)
        if (fullSpacedMatch.isNotEmpty()) return fullSpacedMatch

        // 2. Look for compact Speed Post / India Post pattern e.g. EM123456789IN or JN927526611IN
        val speedPostRegex = Pattern.compile("\\b([A-Z]{2}\\d{9}IN)\\b", Pattern.CASE_INSENSITIVE)
        val spMatcher = speedPostRegex.matcher(text)
        if (spMatcher.find()) {
            return spMatcher.group(1)?.uppercase(Locale.US) ?: ""
        }

        // 3. Look for labeled AWB / Tracking / Article prefix (excluding BNPL NO)
        val labeledRegex = Pattern.compile(
            "(?i)(?:AWB|TRACKING|TRACK\\s*NO|WAYBILL|CN\\s*NO|CONSIGNMENT|ARTICLE\\s*NO|ARTICLE|LR\\s*NO|POD)[\\s.:#-]+([A-Z0-9]{8,22})"
        )
        val matcher = labeledRegex.matcher(text)
        if (matcher.find()) {
            return matcher.group(1)?.trim() ?: ""
        }

        // 4. Look for Ekart pattern FMPC1234567890
        val ekartRegex = Pattern.compile("\\b(FMP[CP]\\d{9,12})\\b", Pattern.CASE_INSENSITIVE)
        val ekartMatcher = ekartRegex.matcher(text)
        if (ekartMatcher.find()) {
            return ekartMatcher.group(1)?.uppercase(Locale.US) ?: ""
        }

        // 5. Look for DTDC pattern (Letter + 8-9 digits)
        val dtdcRegex = Pattern.compile("\\b([BDKPZ]\\d{8,9})\\b", Pattern.CASE_INSENSITIVE)
        val dtdcMatcher = dtdcRegex.matcher(text)
        if (dtdcMatcher.find()) {
            return dtdcMatcher.group(1)?.uppercase(Locale.US) ?: ""
        }

        // 6. Look for standalone 11-14 digit numbers (excluding +091 / 91 prefixed 10-digit mobile numbers!)
        val numericRegex = Pattern.compile("(?<!\\+)\\b(\\d{11,14})\\b")
        val numMatcher = numericRegex.matcher(text)
        while (numMatcher.find()) {
            val candidate = numMatcher.group(1) ?: ""
            // Ensure it's not a +091 / 091 / 91 prefixed mobile number like 0918652018484 or 918652018484
            val isPrefixedMobile = (candidate.length == 13 && candidate.startsWith("091") && candidate[3] in '6'..'9') ||
                (candidate.length == 12 && candidate.startsWith("91") && candidate[2] in '6'..'9') ||
                (candidate.length == 11 && candidate.startsWith("0") && candidate[1] in '6'..'9')
            if (!isPrefixedMobile) {
                return candidate
            }
        }

        // 7. Look for standalone 10 digit number if it doesn't start with 6-9 (not a mobile phone)
        val tenDigitRegex = Pattern.compile("\\b([1-5]\\d{9})\\b")
        val tenMatcher = tenDigitRegex.matcher(text)
        if (tenMatcher.find()) {
            return tenMatcher.group(1) ?: ""
        }

        return ""
    }

    private fun extractPincode(text: String, lines: List<String>): String {
        // Look for any standard 6-digit Indian PIN code (100000..999999)
        // We scan in order of appearance in the active recipient lines so the recipient block's PIN
        // (e.g. 400089) is picked rather than a trailing footer PIN.
        val pinRegex = Pattern.compile("(?<!\\d)([1-9][0-9]{5})(?!\\d)")
        val pinMatcher = pinRegex.matcher(text)
        val candidates = mutableListOf<String>()
        while (pinMatcher.find()) {
            val candidate = pinMatcher.group(1)
            if (candidate != null && !candidate.startsWith("202")) {
                candidates.add(candidate)
            }
        }
        if (candidates.isNotEmpty()) {
            return candidates.first()
        }

        // Labeled fallback
        val labeledRegex = Pattern.compile("(?i)(?:PIN|PINCODE|PIN\\s*CODE|POSTAL|ZIP)[\\s.:#-]+([1-9][0-9]{5})\\b")
        val matcher = labeledRegex.matcher(text)
        if (matcher.find()) {
            return matcher.group(1) ?: ""
        }
        return ""
    }

    private fun extractPhone(text: String, lines: List<String>): String {
        // 1. Check for labeled phone (supports +091, +91, 091, 0 prefixes)
        val labeledRegex = Pattern.compile(
            "(?i)(?:PH|PHONE|TEL|MOBILE|MOB|CONTACT|CELL)[\\s.:#-]+(?:\\+?0?91[\\s\\-.,]*|0)?([6-9]\\d{9})(?!\\d)"
        )
        val matcher = labeledRegex.matcher(text)
        if (matcher.find()) {
            return matcher.group(1) ?: ""
        }

        // 2. Check for +091 / +91 / 091 / standalone 10-digit Indian mobile number
        // e.g. "+0918652018484,,+0918652018484" -> "8652018484"
        val mobileRegex = Pattern.compile("(?:\\+?0?91[\\s\\-.,]*|(?<!\\d)0)?([6-9]\\d{9})(?!\\d)")
        val mobMatcher = mobileRegex.matcher(text)
        if (mobMatcher.find()) {
            return mobMatcher.group(1) ?: ""
        }

        return ""
    }

    private fun extractWeight(text: String, lines: List<String>): String {
        val weightRegex = Pattern.compile(
            "(?i)(?:WT|WEIGHT|GROSS\\s*WT|NET\\s*WT)[\\s.:#-]+(\\d+(?:\\.\\d+)?\\s*(?:kg|kgs|g|gm|gms|lbs))"
        )
        val matcher = weightRegex.matcher(text)
        if (matcher.find()) {
            return matcher.group(1)?.trim() ?: ""
        }

        val standaloneWeight = Pattern.compile("\\b(\\d+(?:\\.\\d+)?\\s*(?:kg|kgs|g|gm|gms))\\b", Pattern.CASE_INSENSITIVE)
        val sMatcher = standaloneWeight.matcher(text)
        if (sMatcher.find()) {
            return sMatcher.group(1)?.trim() ?: ""
        }

        return ""
    }

    private fun extractReference(text: String, ignoreHeaders: Boolean = true): String {
        val refRegex = Pattern.compile(
            "(?i)(?:ORDER\\s*ID|ORDER\\s*NO|ORDER#|REF\\s*NO|REF#|INVOICE|INV\\s*NO|PO\\s*NO)[\\s.:#-]+([A-Z0-9/-]{4,24})"
        )
        val matcher = refRegex.matcher(text)
        if (matcher.find()) {
            return matcher.group(1)?.trim() ?: ""
        }
        return ""
    }

    private fun cleanReferenceLine(line: String, ignoreHeaders: Boolean): String {
        val trimmed = line.trim()
        if (ignoreHeaders && isNoticeOrPostalHeader(trimmed)) return ""
        return trimmed.substringAfter(":").trim()
    }

    private fun extractState(text: String): String {
        for (state in INDIAN_STATES) {
            val stateRegex = Pattern.compile("\\b" + Pattern.quote(state) + "\\b", Pattern.CASE_INSENSITIVE)
            if (stateRegex.matcher(text).find()) {
                return state
            }
        }
        return ""
    }

    private fun extractCity(text: String, state: String): String {
        for (city in INDIAN_CITIES) {
            val cityRegex = Pattern.compile("\\b" + Pattern.quote(city) + "\\b", Pattern.CASE_INSENSITIVE)
            if (cityRegex.matcher(text).find()) {
                return city
            }
        }
        return ""
    }

    private fun extractConsigneeName(lines: List<String>): String {
        // 1. Look for explicit prefix ("TO:", "CONSIGNEE:", "SHIP TO:", "DELIVER TO:", "NAME:")
        for (i in lines.indices) {
            val line = lines[i]
            val lower = line.lowercase(Locale.US)
            if (lower.startsWith("to:") || lower.startsWith("ship to:") || lower.startsWith("deliver to:") || lower.startsWith("consignee:")) {
                val direct = line.substringAfter(":").trim()
                if (direct.length > 2 && !direct.contains("address", ignoreCase = true)) {
                    return cleanName(direct)
                }
                if (i + 1 < lines.size) {
                    val next = lines[i + 1].trim()
                    if (next.length > 2 && !isNoticeOrPostalHeader(next)) return cleanName(next)
                }
            }
        }

        for (line in lines) {
            if (line.contains("Name:", ignoreCase = true)) {
                val candidate = line.substringAfter("Name:", "").substringAfter("name:", "").trim()
                if (candidate.length > 2) return cleanName(candidate)
            }
        }

        // 2. Anchor on the first address line (e.g., "FLAT NO A 2 GRD FLR...") and take the non-header line right above it
        val firstAddressIdx = lines.indexOfFirst { line ->
            !isNoticeOrPostalHeader(line) &&
                !isBarcodeLine(line) &&
                !isPurePhoneLine(line) &&
                isAddressContentLine(line)
        }
        if (firstAddressIdx > 0) {
            for (idx in (firstAddressIdx - 1) downTo 0) {
                val candidate = lines[idx]
                if (!isNoticeOrPostalHeader(candidate) &&
                    !isBarcodeLine(candidate) &&
                    !isPurePhoneLine(candidate) &&
                    !isCourierHeaderOnly(candidate) &&
                    candidate.count { it.isDigit() } <= 2
                ) {
                    val cleaned = cleanName(candidate)
                    if (cleaned.length >= 3) return cleaned
                }
            }
        }

        // 3. Check for corporate/enterprise name anywhere in the top lines
        for (line in lines.take(8)) {
            val cleaned = cleanName(line)
            val lower = cleaned.lowercase(Locale.US)
            if (!isNoticeOrPostalHeader(cleaned) &&
                !isAddressContentLine(cleaned) &&
                CORPORATE_NAME_INDICATORS.any { lower.contains(it) }
            ) {
                return cleaned
            }
        }

        // 4. General likely personal/business name in non-header lines
        for (line in lines.take(8)) {
            val cleaned = cleanName(line)
            if (!isNoticeOrPostalHeader(cleaned) &&
                !isBarcodeLine(cleaned) &&
                !isPurePhoneLine(cleaned) &&
                !isAddressContentLine(cleaned) &&
                !isCourierHeaderOnly(cleaned) &&
                isLikelyName(cleaned)
            ) {
                return cleaned
            }
        }

        return ""
    }

    private fun extractShipperName(lines: List<String>): String {
        for (i in lines.indices) {
            val line = lines[i]
            val lower = line.lowercase(Locale.US)
            if (lower.startsWith("from:") || lower.startsWith("shipper:") || lower.startsWith("return to:") || lower.startsWith("seller:")) {
                val direct = line.substringAfter(":").trim()
                if (direct.length > 2) return cleanName(direct)
                if (i + 1 < lines.size) return cleanName(lines[i + 1].trim())
            }
        }
        return ""
    }

    private fun buildCleanAddress(
        addressLines: List<String>,
        allActiveLines: List<String>,
        consigneeName: String,
        city: String,
        state: String,
        pincode: String
    ): String {
        val rawCandidates = if (addressLines.isNotEmpty()) addressLines else allActiveLines
        val filtered = rawCandidates.mapNotNull { line ->
            val trimmed = line.trim().trim(',').trim()
            val lower = trimmed.lowercase(Locale.US)
            when {
                trimmed.length <= 2 -> null
                consigneeName.isNotEmpty() && trimmed.equals(consigneeName, ignoreCase = true) -> null
                consigneeName.isNotEmpty() && cleanName(trimmed).equals(consigneeName, ignoreCase = true) -> null
                isNoticeOrPostalHeader(trimmed) -> null
                isBarcodeLine(trimmed) -> null
                isPurePhoneLine(trimmed) -> null
                hasLabeledAwb(trimmed) -> null
                hasLabeledPhone(trimmed) -> null
                isReferenceLine(trimmed) -> null
                lower.startsWith("to:") || lower.startsWith("consignee:") -> null
                lower.startsWith("weight:") || lower.startsWith("wt:") -> null
                else -> trimmed.replace(",,", ", ").replace("\\s+,".toRegex(), ",")
            }
        }

        if (filtered.isNotEmpty()) {
            return filtered.joinToString(", ")
        }

        return if (city.isNotEmpty()) "$city, PIN - $pincode" else ""
    }

    private fun isLikelyName(line: String): Boolean {
        val cleaned = cleanName(line)
        if (cleaned.length < 3 || cleaned.length > 42) return false
        if (cleaned.any { it.isDigit() }) return false
        val words = cleaned.split("\\s+".toRegex()).filter { it.isNotEmpty() }
        if (words.size !in 1..5) return false
        return words.all { word ->
            word[0].isUpperCase() || word.all { !it.isLetter() || it.isUpperCase() }
        }
    }

    fun cleanName(name: String): String {
        return name
            .replace("(?i)^(to|ship\\s*to|deliver\\s*to|consignee|name)[:\\s-]+".toRegex(), "")
            .trim()
            .trim(',', '.', ';', ':', '-', '*')
            .trim()
    }
}
