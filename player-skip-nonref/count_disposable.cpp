#include "DisposablePictures.h"

#include <cstdio>
#include <fstream>
#include <iostream>
#include <iterator>
#include <string>
#include <vector>

int main(int argc, char **argv) {
    std::ifstream media(argv[1], std::ios::binary);
    std::vector<uint8_t> bytes((std::istreambuf_iterator<char>(media)), std::istreambuf_iterator<char>());
    std::ifstream extraFile(argv[2], std::ios::binary);
    std::vector<uint8_t> extradata((std::istreambuf_iterator<char>(extraFile)), std::istreambuf_iterator<char>());
    clip::NalCodec codec = std::string(argv[3]) == "hevc" ? clip::NalCodec::Hevc : clip::NalCodec::H264;
    clip::DisposablePictures pictures(codec, extradata.data(), extradata.size());
    long pos = 0;
    long size = 0;
    int total = 0;
    int disposable = 0;
    while (std::cin >> pos >> size) {
        ++total;
        if (pictures.matches(bytes.data() + pos, static_cast<size_t>(size))) ++disposable;
    }
    std::printf("%s packets=%d disposable=%d share=%.1f%%\n", argv[1], total, disposable, 100.0 * disposable / total);
    return 0;
}
