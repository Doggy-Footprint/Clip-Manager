#include "Utf16.h"

#include <cassert>
#include <cstdio>
#include <string>

using clip::utf8ToUtf16;

namespace {

void test_P10_normal_asciiAndKoreanDecode() {
    assert(utf8ToUtf16("eng") == u"eng");
    assert(utf8ToUtf16("두 번째 자막") == u"두 번째 자막");
}

void test_P10_normal_fourByteSequenceBecomesASurrogatePair() {
    std::u16string smile = utf8ToUtf16("hi \xF0\x9F\x98\x80");

    assert(smile.size() == 5);
    assert(smile[3] == 0xD83D);
    assert(smile[4] == 0xDE00);
}

void test_P10_edge_invalidBytesBecomeReplacementCharacters() {
    assert(utf8ToUtf16("a\xFF" "b") == u"a�b");
    assert(utf8ToUtf16("\xC7\xD1") == u"��");
    assert(utf8ToUtf16("cut \xE2\x82") == u"cut �");
    assert(utf8ToUtf16("\xC0\xAF") == u"��");
}

void test_P10_boundary_emptyStaysEmpty() {
    assert(utf8ToUtf16("").empty());
}

}

int main() {
    test_P10_normal_asciiAndKoreanDecode();
    test_P10_normal_fourByteSequenceBecomesASurrogatePair();
    test_P10_edge_invalidBytesBecomeReplacementCharacters();
    test_P10_boundary_emptyStaysEmpty();

    std::printf("Utf16 tests: all passed\n");
    return 0;
}
