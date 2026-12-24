#!/usr/bin/env python3
"""Draws the 16x16 item icons of the Titan Battery, Titan Plating and XO-16 Drum and writes their model files."""
import json, os
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'titans')

def icon(draw_fn, name):
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    draw_fn(d)
    im.save(os.path.join(ROOT, 'textures', 'item', name + '.png'))
    with open(os.path.join(ROOT, 'models', 'item', name + '.json'), 'w') as f:
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "titans:item/" + name}}, f)
    with open(os.path.join(ROOT, 'items', name + '.json'), 'w') as f:
        json.dump({"model": {"type": "minecraft:model", "model": "titans:item/" + name}}, f)

DARK, MID, LIGHT = (43, 52, 58, 255), (86, 101, 108, 255), (150, 168, 174, 255)
ORANGE, YELLOW, RED, GREEN = (214, 120, 40, 255), (255, 214, 80, 255), (200, 60, 50, 255), (126, 235, 211, 255)

def battery(d):
    d.rectangle([4, 3, 11, 14], fill=DARK)
    d.rectangle([5, 4, 10, 13], fill=MID)
    d.rectangle([6, 1, 9, 2], fill=LIGHT)           # terminal
    d.rectangle([5, 12, 10, 13], fill=DARK)
    d.polygon([(9, 5), (6, 9), (8, 9), (7, 12), (10, 8), (8, 8)], fill=YELLOW)   # the charge bolt
    d.line([(5, 4), (5, 11)], fill=LIGHT)

def plating(d):
    d.polygon([(2, 5), (13, 2), (14, 11), (4, 14)], fill=DARK)
    d.polygon([(3, 5), (12, 3), (13, 10), (5, 13)], fill=MID)
    d.line([(3, 5), (12, 3)], fill=LIGHT)
    d.rectangle([4, 6, 5, 7], fill=ORANGE)
    d.rectangle([10, 5, 11, 6], fill=ORANGE)
    d.rectangle([6, 10, 7, 11], fill=ORANGE)
    d.line([(6, 7), (11, 8)], fill=DARK)

def drum(d):
    d.ellipse([2, 2, 13, 13], fill=DARK)
    d.ellipse([3, 3, 12, 12], fill=MID)
    d.ellipse([5, 5, 10, 10], fill=DARK)
    d.ellipse([7, 7, 8, 8], fill=LIGHT)
    for x, y in ((7, 3), (7, 11), (3, 7), (11, 7)):
        d.point((x, y), fill=ORANGE)
    d.rectangle([11, 1, 14, 3], fill=ORANGE)          # the belt feed
    d.line([(12, 3), (12, 5)], fill=YELLOW)

icon(battery, 'titan_battery')
icon(plating, 'titan_plating')
icon(drum, 'xo16_drum')
print('icons written')
