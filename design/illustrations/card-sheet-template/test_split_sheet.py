#!/usr/bin/env python3
"""Regression tests with exact synthetic scene bounds; no image generation."""
import unittest
from unittest.mock import patch
from pathlib import Path
import tempfile
import split_sheet
from split_sheet import detect_regions,fit_region


def fixture(xt=600,xb=600,yl=450,yr=450):
    width,height=1200,900
    colors=[bytes((226,35,40)),bytes((30,210,45)),bytes((25,40,225)),bytes((230,210,30))]
    pixels=bytearray()
    for y in range(height):
        # Supported fixtures have a shared horizontal seam or common vertical seam.
        for x in range(width):
            split=xt if y<min(yl,yr) else xb
            column=0 if x<split else 1
            row=0 if y<(yl if column==0 else yr) else 1
            pixels.extend(colors[row*2+column])
    return width,height,pixels,colors


class SplitTests(unittest.TestCase):
    def assert_clean(self,xt=600,xb=600,yl=450,yr=450):
        w,h,pixels,colors=fixture(xt,xb,yl,yr)
        cells,diagnostics=detect_regions(pixels,w,h)
        for index,cell in enumerate(cells):
            x,y,cw,ch=fit_region(cell)
            self.assertEqual(cw*3,ch*4)
            # Every retained pixel must be from the intended scene, including edges.
            for yy in range(y,y+ch):
                line=bytes(pixels[(yy*w+x)*3:(yy*w+x+cw)*3])
                self.assertEqual(line,colors[index]*cw)
        return diagnostics

    def test_centered_four_scenes(self):
        self.assert_clean()

    def test_horizontal_offset_not_cut_at_half(self):
        result=self.assert_clean(yl=445,yr=445)
        self.assertEqual(result['horizontal_left']['position'],445)

    def test_different_vertical_cuts_by_row(self):
        result=self.assert_clean(xt=603,xb=597)
        self.assertEqual(result['vertical_top']['position'],603)
        self.assertEqual(result['vertical_bottom']['position'],597)

    def test_staggered_horizontal_cuts(self):
        result=self.assert_clean(yl=447,yr=451)
        self.assertEqual(result['horizontal_left']['position'],447)
        self.assertEqual(result['horizontal_right']['position'],451)

    def test_no_boundary_never_falls_back_to_center(self):
        with self.assertRaisesRegex(ValueError,'Ambiguous'):
            detect_regions(bytes((100,100,100))*1200*900,1200,900)

    def test_unsafe_crop_rejected(self):
        with self.assertRaisesRegex(ValueError,'more than'):
            fit_region((0,0,700,200))

    def test_explicit_regions_cannot_target_another_source(self):
        with tempfile.TemporaryDirectory() as directory:
            source=Path(directory)/'source';source.write_bytes(b'original-source')
            with patch.object(split_sheet,'read_pixels',return_value=(800,600,b'')):
                with self.assertRaisesRegex(ValueError,'matching source_sha256'):
                    split_sheet.plan(source,{'source_sha256':'wrong','confirmed_by_visual_review':True})

    def test_explicit_overlapping_regions_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            source=Path(directory)/'source';source.write_bytes(b'original-source')
            with patch.object(split_sheet,'read_pixels',return_value=(800,600,b'')):
                with self.assertRaisesRegex(ValueError,'overlap'):
                    split_sheet.plan(source,{'source_sha256':split_sheet.sha256(source),
                        'confirmed_by_visual_review':True,'regions':[[0,0,400,300]]*4})


if __name__=='__main__':
    unittest.main()
