#include "DisplayGeometry.h"

#include <cassert>
#include <cmath>
#include <cstdio>

using clip::DisplayGeometry;
using clip::displayGeometry;

namespace {

bool same(DisplayGeometry actual, int width, int height, int clockwiseDegrees) {
    return actual.width == width && actual.height == height && actual.clockwiseDegrees == clockwiseDegrees;
}

void test_PL2_normal_phonePortraitClipShowsTallAndTurnsClockwise() {
    assert(same(displayGeometry(1920, 1080, 1, 1, -90.0), 1080, 1920, 90));
}

void test_PL2_normal_displayRotationNinetyFixtureShowsTallAndTurnsCounterClockwise() {
    assert(same(displayGeometry(640, 360, 0, 1, 90.0), 360, 640, 270));
}

void test_PL2_normal_upsideDownClipKeepsItsSizeAndTurnsHalfway() {
    assert(same(displayGeometry(1280, 720, 1, 1, 180.0), 1280, 720, 180));
    assert(same(displayGeometry(1280, 720, 1, 1, -180.0), 1280, 720, 180));
}

void test_PL2_edge_matrixRotationIsRoundedToTheNearestQuarterTurn() {
    assert(same(displayGeometry(1920, 1080, 1, 1, -89.99), 1080, 1920, 90));
    assert(same(displayGeometry(1920, 1080, 1, 1, 270.02), 1080, 1920, 90));
    assert(same(displayGeometry(1920, 1080, 1, 1, 0.01), 1920, 1080, 0));
}

void test_PL2_edge_sampleAspectStretchesTheCodedWidthBeforeTheTurn() {
    assert(same(displayGeometry(720, 480, 32, 27, -90.0), 480, 853, 90));
}

void test_PL2_boundary_clipWithoutDisplayMatrixIsShownAsCoded() {
    assert(same(displayGeometry(1280, 720, 1, 1, std::nan("")), 1280, 720, 0));
    assert(same(displayGeometry(720, 480, 32, 27, std::nan("")), 853, 480, 0));
    assert(same(displayGeometry(1280, 720, 0, 1, 0.0), 1280, 720, 0));
}

}

int main() {
    test_PL2_normal_phonePortraitClipShowsTallAndTurnsClockwise();
    test_PL2_normal_displayRotationNinetyFixtureShowsTallAndTurnsCounterClockwise();
    test_PL2_normal_upsideDownClipKeepsItsSizeAndTurnsHalfway();
    test_PL2_edge_matrixRotationIsRoundedToTheNearestQuarterTurn();
    test_PL2_edge_sampleAspectStretchesTheCodedWidthBeforeTheTurn();
    test_PL2_boundary_clipWithoutDisplayMatrixIsShownAsCoded();

    std::printf("DisplayGeometry tests: all passed\n");
    return 0;
}
