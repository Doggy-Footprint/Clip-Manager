#pragma once

#include <cstdint>
#include <string>

namespace clip {

inline std::u16string utf8ToUtf16(const std::string &utf8) {
    constexpr char16_t kReplacement = 0xFFFD;
    std::u16string out;
    out.reserve(utf8.size());
    size_t i = 0;
    while (i < utf8.size()) {
        auto lead = static_cast<uint8_t>(utf8[i]);
        int extra = lead < 0x80 ? 0 : lead >= 0xC2 && lead < 0xE0 ? 1 : lead >= 0xE0 && lead < 0xF0 ? 2
                  : lead >= 0xF0 && lead < 0xF5 ? 3 : -1;
        if (extra < 0) {
            out += kReplacement;
            ++i;
            continue;
        }
        uint32_t codePoint = extra == 0 ? lead : lead & (0x3F >> extra);
        size_t consumed = 1;
        while (consumed <= static_cast<size_t>(extra) && i + consumed < utf8.size() &&
               (static_cast<uint8_t>(utf8[i + consumed]) & 0xC0) == 0x80) {
            codePoint = (codePoint << 6) | (static_cast<uint8_t>(utf8[i + consumed]) & 0x3F);
            ++consumed;
        }
        i += consumed;
        bool complete = consumed == static_cast<size_t>(extra) + 1;
        bool overlong = (extra == 2 && codePoint < 0x800) || (extra == 3 && codePoint < 0x10000);
        bool outOfRange = codePoint > 0x10FFFF || (codePoint >= 0xD800 && codePoint <= 0xDFFF);
        if (!complete || overlong || outOfRange) {
            out += kReplacement;
        } else if (codePoint >= 0x10000) {
            codePoint -= 0x10000;
            out += static_cast<char16_t>(0xD800 + (codePoint >> 10));
            out += static_cast<char16_t>(0xDC00 + (codePoint & 0x3FF));
        } else {
            out += static_cast<char16_t>(codePoint);
        }
    }
    return out;
}

}
