#include "DisposablePictures.h"

#include <cassert>
#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <initializer_list>
#include <random>
#include <vector>

using clip::DisposablePictures;
using clip::NalCodec;

namespace {

using Bytes = std::vector<uint8_t>;

const Bytes kAvcC = {0x01, 0x64, 0x00, 0x1f, 0xff, 0xe1, 0x00, 0x1a, 0x67, 0x64, 0x00, 0x1f, 0xac, 0xd9, 0x40,
                     0x50, 0x05, 0xbb, 0x01, 0x10, 0x00, 0x00, 0x03, 0x00, 0x10, 0x00, 0x00, 0x03, 0x03, 0xc0,
                     0xf1, 0x83, 0x19, 0x60, 0x01, 0x00, 0x04, 0x68, 0xef, 0x8f, 0xcb, 0xfd, 0xf8, 0xf8, 0x00};
const Bytes kH264AnnexBExtradata = {0x00, 0x00, 0x00, 0x01, 0x67, 0x64, 0x00, 0x1f, 0xac, 0xd9, 0x40, 0x50, 0x05,
                                    0xbb, 0x01, 0x10, 0x00, 0x00, 0x03, 0x00, 0x10, 0x00, 0x00, 0x03, 0x03, 0xc0,
                                    0xf1, 0x83, 0x19, 0x60, 0x00, 0x00, 0x00, 0x01, 0x68, 0xef, 0x8f, 0xcb};
const Bytes kH264Sps = {0x67, 0x64, 0x00, 0x1f, 0xac, 0xd9, 0x40, 0x50};
const Bytes kH264Pps = {0x68, 0xef, 0x8f, 0xcb};
const Bytes kH264Sei = {0x06, 0x05, 0xff, 0xff, 0xa9, 0xdc, 0x45, 0xe9};
const Bytes kH264Aud = {0x09, 0xf0};
const Bytes kH264Idr = {0x65, 0x88, 0x84, 0x00, 0x33, 0xff, 0xd2, 0x78};
const Bytes kH264ReferenceP = {0x41, 0x9a, 0x22, 0x18, 0x86, 0x7f, 0xfe, 0x9e};
const Bytes kH264NonReferenceB = {0x01, 0x9e, 0x41, 0x44, 0x27, 0xff};

Bytes hvcCWithTemporalLayers(int layers) {
    Bytes hvcC = {0x01, 0x02, 0x20, 0x00, 0x00, 0x00, 0x90, 0x00, 0x00, 0x00, 0x00, 0x00,
                  0x96, 0xf0, 0x00, 0xfc, 0xfd, 0xfa, 0xfa, 0x00, 0x00, 0x0f, 0x04};
    hvcC[21] = static_cast<uint8_t>((hvcC[21] & 0xC7) | (layers << 3));
    return hvcC;
}

const Bytes kHevcAnnexBExtradata = {
        0x00, 0x00, 0x00, 0x01, 0x40, 0x01, 0x0c, 0x01, 0xff, 0xff, 0x01, 0x60, 0x00, 0x00, 0x03, 0x00, 0x90, 0x00,
        0x00, 0x03, 0x00, 0x00, 0x03, 0x00, 0x7b, 0x95, 0x98, 0x09, 0x00, 0x00, 0x00, 0x01, 0x42, 0x01, 0x01, 0x01,
        0x60, 0x00, 0x00, 0x03, 0x00, 0x90, 0x00, 0x00, 0x03, 0x00, 0x00, 0x03, 0x00, 0x7b, 0xa0, 0x03, 0xc0, 0x80};
const Bytes kHevcSps = {0x42, 0x01, 0x01, 0x02, 0x20, 0x00, 0x00, 0x03};
const Bytes kHevcAud = {0x46, 0x01, 0x50};
const Bytes kHevcIdr = {0x28, 0x01, 0xaf, 0x08, 0x41, 0x10, 0xf0, 0xa9};
const Bytes kHevcCra = {0x2a, 0x01, 0xaf, 0xe8, 0x59, 0x48, 0xc9, 0xc7};
const Bytes kHevcTrailR = {0x02, 0x01, 0xd0, 0x29, 0x4b, 0xe1, 0x0c, 0x20};
const Bytes kHevcRaslR = {0x12, 0x01, 0xff, 0x02, 0x27, 0x52, 0xd7, 0xdc};
const Bytes kHevcTrailN = {0x00, 0x01, 0xe0, 0x24, 0xf5, 0x5f, 0xa2, 0x40};
const Bytes kHevcRaslN = {0x10, 0x01, 0xfe, 0xc6, 0xf5, 0x55, 0xf4, 0x89};

Bytes inTemporalLayer(Bytes nal, int temporalId) {
    nal[1] = static_cast<uint8_t>((nal[1] & 0xF8) | (temporalId + 1));
    return nal;
}

Bytes inLayer(Bytes nal, int layerId) {
    nal[0] = static_cast<uint8_t>((nal[0] & 0xFE) | (layerId >> 5));
    nal[1] = static_cast<uint8_t>((nal[1] & 0x07) | ((layerId & 0x1F) << 3));
    return nal;
}

Bytes lengthPrefixed(std::initializer_list<Bytes> nals) {
    Bytes packet;
    for (const Bytes &nal : nals) {
        uint32_t size = static_cast<uint32_t>(nal.size());
        packet.insert(packet.end(), {static_cast<uint8_t>(size >> 24), static_cast<uint8_t>(size >> 16),
                                     static_cast<uint8_t>(size >> 8), static_cast<uint8_t>(size)});
        packet.insert(packet.end(), nal.begin(), nal.end());
    }
    return packet;
}

Bytes annexB(std::initializer_list<Bytes> nals) {
    Bytes packet;
    for (const Bytes &nal : nals) {
        packet.insert(packet.end(), {0x00, 0x00, 0x00, 0x01});
        packet.insert(packet.end(), nal.begin(), nal.end());
    }
    return packet;
}

DisposablePictures stream(NalCodec codec, const Bytes &extradata) {
    return DisposablePictures(codec, extradata.data(), extradata.size());
}

bool disposable(const DisposablePictures &pictures, const Bytes &packet) {
    return pictures.matches(packet.data(), packet.size());
}

void h264NonReferencePictureIsDisposable() {
    DisposablePictures mp4 = stream(NalCodec::H264, kAvcC);
    DisposablePictures ts = stream(NalCodec::H264, kH264AnnexBExtradata);

    assert(disposable(mp4, lengthPrefixed({kH264NonReferenceB})));
    assert(disposable(ts, annexB({kH264Aud, kH264NonReferenceB})));
}

void h264ReferencePicturesAreNotDisposable() {
    DisposablePictures mp4 = stream(NalCodec::H264, kAvcC);
    DisposablePictures ts = stream(NalCodec::H264, kH264AnnexBExtradata);

    assert(!disposable(mp4, lengthPrefixed({kH264ReferenceP})));
    assert(!disposable(mp4, lengthPrefixed({kH264Sei, kH264Idr})));
    assert(!disposable(ts, annexB({kH264Aud, kH264ReferenceP})));
    assert(!disposable(ts, annexB({kH264Aud, kH264Sps, kH264Pps, kH264Sei, kH264Idr})));
}

void h264PacketWithAReferenceFieldAfterANonReferenceFieldIsNotDisposable() {
    DisposablePictures mp4 = stream(NalCodec::H264, kAvcC);

    assert(!disposable(mp4, lengthPrefixed({kH264NonReferenceB, kH264ReferenceP})));
}

void h264NonReferencePictureCarryingParameterSetsIsNotDisposable() {
    DisposablePictures ts = stream(NalCodec::H264, kH264AnnexBExtradata);

    assert(!disposable(ts, annexB({kH264Aud, kH264Sps, kH264Pps, kH264NonReferenceB})));
    assert(!disposable(ts, annexB({kH264Aud, kH264Pps, kH264NonReferenceB})));
}

void h264LengthSizeComesFromTheAvcC() {
    Bytes twoByteAvcC = kAvcC;
    twoByteAvcC[4] = 0xfd;
    Bytes packet = {0x00, static_cast<uint8_t>(kH264NonReferenceB.size())};
    packet.insert(packet.end(), kH264NonReferenceB.begin(), kH264NonReferenceB.end());

    assert(disposable(stream(NalCodec::H264, twoByteAvcC), packet));
    assert(!disposable(stream(NalCodec::H264, kAvcC), packet));
}

void hevcSubLayerNonReferencePicturesAreDisposable() {
    DisposablePictures mp4 = stream(NalCodec::Hevc, hvcCWithTemporalLayers(1));
    DisposablePictures ts = stream(NalCodec::Hevc, kHevcAnnexBExtradata);

    assert(disposable(mp4, lengthPrefixed({kHevcTrailN})));
    assert(disposable(mp4, lengthPrefixed({kHevcRaslN})));
    assert(disposable(ts, annexB({kHevcAud, kHevcTrailN})));
}

void hevcReferencePicturesAreNotDisposable() {
    DisposablePictures mp4 = stream(NalCodec::Hevc, hvcCWithTemporalLayers(1));
    DisposablePictures ts = stream(NalCodec::Hevc, kHevcAnnexBExtradata);

    for (const Bytes &picture : {kHevcIdr, kHevcCra, kHevcTrailR, kHevcRaslR}) {
        assert(!disposable(mp4, lengthPrefixed({picture})));
        assert(!disposable(ts, annexB({kHevcAud, picture})));
    }
}

void hevcNonReferencePictureBelowTheHighestTemporalLayerIsNotDisposable() {
    DisposablePictures threeLayers = stream(NalCodec::Hevc, hvcCWithTemporalLayers(3));

    assert(!disposable(threeLayers, lengthPrefixed({inTemporalLayer(kHevcTrailN, 0)})));
    assert(!disposable(threeLayers, lengthPrefixed({inTemporalLayer(kHevcTrailN, 1)})));
    assert(disposable(threeLayers, lengthPrefixed({inTemporalLayer(kHevcTrailN, 2)})));
    assert(!disposable(threeLayers, lengthPrefixed({inTemporalLayer(kHevcTrailR, 2)})));
}

void hevcWithUnknownTemporalLayersIsNeverDisposable() {
    DisposablePictures unknownInHvcC = stream(NalCodec::Hevc, hvcCWithTemporalLayers(0));
    DisposablePictures tsWithoutSps = stream(NalCodec::Hevc, {});

    assert(!disposable(unknownInHvcC, lengthPrefixed({kHevcTrailN})));
    assert(!disposable(tsWithoutSps, annexB({kHevcAud, kHevcTrailN})));
}

void hevcTemporalLayersComeFromTheSpsInAnnexBExtradata() {
    Bytes twoSubLayers = kHevcAnnexBExtradata;
    twoSubLayers[34] = 0x03;
    DisposablePictures ts = stream(NalCodec::Hevc, twoSubLayers);

    assert(!disposable(ts, annexB({kHevcAud, kHevcTrailN})));
    assert(disposable(ts, annexB({kHevcAud, inTemporalLayer(kHevcTrailN, 1)})));
}

void hevcNonReferencePictureCarryingAParameterSetIsNotDisposable() {
    DisposablePictures ts = stream(NalCodec::Hevc, kHevcAnnexBExtradata);

    assert(!disposable(ts, annexB({kHevcAud, kHevcSps, kHevcTrailN})));
    assert(!disposable(ts, annexB({kHevcAud, kHevcTrailN, kHevcSps})));
}

void hevcPictureOutsideTheBaseLayerIsNotDisposable() {
    DisposablePictures mp4 = stream(NalCodec::Hevc, hvcCWithTemporalLayers(1));

    assert(!disposable(mp4, lengthPrefixed({kHevcTrailN, inLayer(kHevcTrailN, 1)})));
}

void otherCodecsAreNeverDisposable() {
    DisposablePictures other = stream(NalCodec::Other, kAvcC);
    DisposablePictures unparsed;

    assert(!disposable(other, lengthPrefixed({kH264NonReferenceB})));
    assert(!disposable(unparsed, lengthPrefixed({kH264NonReferenceB})));
}

void packetWithoutAPictureIsNotDisposable() {
    assert(!disposable(stream(NalCodec::H264, kAvcC), lengthPrefixed({kH264Sei})));
    assert(!disposable(stream(NalCodec::Hevc, kHevcAnnexBExtradata), annexB({kHevcAud})));
    assert(!disposable(stream(NalCodec::H264, kAvcC), {}));
    assert(!stream(NalCodec::H264, kAvcC).matches(nullptr, 0));
    assert(!stream(NalCodec::Hevc, kHevcAnnexBExtradata).matches(nullptr, 0));
}

void truncatedPacketIsNotDisposable() {
    DisposablePictures mp4 = stream(NalCodec::H264, kAvcC);
    Bytes whole = lengthPrefixed({kH264NonReferenceB, kH264NonReferenceB});

    size_t firstNalEnd = whole.size() / 2;
    for (size_t cut = 0; cut < whole.size(); ++cut) {
        Bytes prefix(whole.begin(), whole.begin() + static_cast<std::ptrdiff_t>(cut));
        assert(disposable(mp4, prefix) == (cut == firstNalEnd));
    }
    assert(!disposable(mp4, {0x00, 0x00, 0x00, 0x76, 0x01, 0x9e, 0x41, 0x44}));
}

void malformedNalHeaderIsNotDisposable() {
    assert(!disposable(stream(NalCodec::H264, kAvcC), lengthPrefixed({{0x81, 0x9e, 0x41}})));
    assert(!disposable(stream(NalCodec::Hevc, hvcCWithTemporalLayers(1)), lengthPrefixed({{0x00, 0x00, 0xe0}})));
    assert(!disposable(stream(NalCodec::Hevc, hvcCWithTemporalLayers(1)), lengthPrefixed({{0x00}})));
    assert(!disposable(stream(NalCodec::H264, kAvcC), lengthPrefixed({{}, kH264NonReferenceB})));
}

void malformedExtradataMakesNothingDisposable() {
    assert(!disposable(stream(NalCodec::H264, {0x01, 0x64, 0x00, 0x1f}), lengthPrefixed({kH264NonReferenceB})));
    assert(!disposable(stream(NalCodec::H264, {0x67, 0x64, 0x00, 0x1f, 0xff, 0xe1, 0x00}),
                       lengthPrefixed({kH264NonReferenceB})));
    assert(!disposable(stream(NalCodec::Hevc, Bytes(kAvcC.begin(), kAvcC.begin() + 20)),
                       lengthPrefixed({kHevcTrailN})));
}

void randomBytesAreNeverDisposable() {
    std::mt19937 random(20261205);
    std::uniform_int_distribution<int> byte(0, 255);
    std::uniform_int_distribution<int> length(0, 96);
    std::vector<DisposablePictures> streams = {
            stream(NalCodec::H264, kAvcC), stream(NalCodec::H264, kH264AnnexBExtradata),
            stream(NalCodec::Hevc, hvcCWithTemporalLayers(1)), stream(NalCodec::Hevc, kHevcAnnexBExtradata)};
    for (int round = 0; round < 50'000; ++round) {
        Bytes garbage(static_cast<size_t>(length(random)));
        for (uint8_t &value : garbage) value = static_cast<uint8_t>(byte(random));
        for (const DisposablePictures &pictures : streams) assert(!disposable(pictures, garbage));
        Bytes extradata(static_cast<size_t>(length(random)));
        for (uint8_t &value : extradata) value = static_cast<uint8_t>(byte(random));
        stream(NalCodec::H264, extradata).matches(garbage.data(), garbage.size());
        stream(NalCodec::Hevc, extradata).matches(garbage.data(), garbage.size());
    }
}

}

int main() {
    h264NonReferencePictureIsDisposable();
    h264ReferencePicturesAreNotDisposable();
    h264PacketWithAReferenceFieldAfterANonReferenceFieldIsNotDisposable();
    h264NonReferencePictureCarryingParameterSetsIsNotDisposable();
    h264LengthSizeComesFromTheAvcC();
    hevcSubLayerNonReferencePicturesAreDisposable();
    hevcReferencePicturesAreNotDisposable();
    hevcNonReferencePictureBelowTheHighestTemporalLayerIsNotDisposable();
    hevcWithUnknownTemporalLayersIsNeverDisposable();
    hevcTemporalLayersComeFromTheSpsInAnnexBExtradata();
    hevcNonReferencePictureCarryingAParameterSetIsNotDisposable();
    hevcPictureOutsideTheBaseLayerIsNotDisposable();
    otherCodecsAreNeverDisposable();
    packetWithoutAPictureIsNotDisposable();
    truncatedPacketIsNotDisposable();
    malformedNalHeaderIsNotDisposable();
    malformedExtradataMakesNothingDisposable();
    randomBytesAreNeverDisposable();

    std::printf("DisposablePictures tests: all passed\n");
    return 0;
}
