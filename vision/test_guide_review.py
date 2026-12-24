import unittest
import numpy as np
from guide_review import evidence, minor_shift


class RecordingEvidence(unittest.TestCase):
    def classify(self, events, changed=True, direction='left'):
        before = np.zeros((32, 32, 3), dtype=np.uint8)
        after = before + (90 if changed else 0)
        rows = [dict(ms=t, event='TYPE_'+kind, dx=dx, dy=0) for t, kind, dx in events]
        return evidence(100, 800, rows, (100, 0, 0, direction, 50), before, after, 1)

    def test_page_slide_is_a_click(self):
        r = self.classify([(185, 'VIEW_CLICKED', 0), (260, 'WINDOW_STATE_CHANGED', 0),
                           (290, 'WINDOW_STATE_CHANGED', 0)])
        self.assertEqual((r['label'], r['after_page']), ('TAP', 2))

    def test_large_feed_scroll_is_same_page(self):
        self.assertEqual(self.classify([])['after_page'], 1)

    def test_click_and_recenter_is_still_a_click(self):
        r = self.classify([(180,'VIEW_CLICKED',0), (300,'VIEW_SCROLLED',-524)])
        self.assertEqual((r['label'], r['after_page']), ('TAP', 1))

    def test_scroll_without_click(self):
        r = self.classify([(288,'VIEW_SCROLLED',360), (396,'VIEW_SCROLLED',346)], direction='uncertain')
        self.assertEqual((r['label'], r['click_ms']), ('CONTENT LEFT', []))

    def test_no_change_with_stale_scroll(self):
        r = self.classify([(115,'VIEW_SCROLLED',3), (810,'VIEW_CLICKED',0)], changed=False)
        self.assertEqual(r['label'], 'UNCLEAR')

    def test_minor_shift_preserves_new_content(self):
        row = dict(screen_width=1440, screen_height=3168)
        before = np.random.default_rng(7).integers(0, 256, (792,360,3), dtype=np.uint8)
        after = np.roll(before, -5, axis=0)
        after[:100] = before[:100]
        self.assertTrue(minor_shift(before, after, 0, 20, row))
        after[300:340,50:120] = 0
        self.assertFalse(minor_shift(before, after, 0, 20, row))
        self.assertFalse(minor_shift(before, before, 800, 0, row))

    def test_gesture_tolerance(self):
        from touch_flow import motion
        base = np.random.default_rng(8).integers(0, 256, (300,360), dtype=np.uint8)
        for distance, expected in [(5, 'no_clear_motion'), (10, 'up'), (18, 'up')]:
            frames = [np.roll(base, -step, axis=0) for step in range(distance+1)]
            self.assertEqual(motion(frames,180,150)[0], expected)

    def test_skip_only_unchanged_or_minor(self):
        from guide_review import skip_reason
        item = self.classify([], changed=False, direction='no_clear_motion')
        item['minor_shift'] = False
        self.assertTrue(skip_reason(item))
        for field,value in [('click_ms',[180]), ('window_ms',[220]), ('changed_fraction',.001),
                            ('early_scroll_px',[50,0]), ('raw_flow','up')]:
            self.assertIsNone(skip_reason({**item, field:value}))
        self.assertTrue(skip_reason({**item, 'minor_shift':True, 'early_scroll_px':[0,20]}))

    def test_moving_strip(self):
        from guide_review import focus_band
        a = np.zeros((792,360,3), np.uint8)
        b = a.copy()
        b[270:345] = 255
        b[50:70] = 255
        self.assertEqual(focus_band(a,b,300), (258,357))

    def test_motion_arrows(self):
        from guide_review import arrow_size, draw_motion
        self.assertLess(arrow_size(.05), arrow_size(.7))
        self.assertEqual(arrow_size(1), arrow_size(2))
        for direction in ('UP', 'DOWN', 'LEFT', 'RIGHT'):
            im = np.zeros((200, 200, 3), np.uint8)
            draw_motion(im, 100, 100, direction, arrow_size(1), (255,255,255))
            y, x = np.where(im[:,:,0] > 0)
            self.assertTrue(x.min()>45 and x.max()<155)
            axis = x if direction in ('LEFT', 'RIGHT') else y
            self.assertEqual(bool(axis.mean()>100), direction in ('RIGHT','DOWN'))

    def test_reversal_uses_visible_endpoints(self):
        from guide_review import reconcile_motion
        a = np.random.default_rng(10).integers(0, 256, (500,360,3), dtype=np.uint8)
        b = np.roll(a, 100, axis=0)
        b[:100] = a[:100]
        item = dict(label='EST. CONTENT UP', raw_flow='up')
        reconcile_motion(item, a, b)
        self.assertTrue(item['reversal'])
        self.assertEqual(item['label'], 'EST. CONTENT DOWN')
        self.assertAlmostEqual(item['net_shift_px'], 100, delta=1)

    def test_generic_prompt(self):
        from guide_review import OPTIONS, STATE
        text = (STATE+' '+' '.join(OPTIONS.values())).lower()
        for term in ('swiggy', 'amazon', 'restaurant', 'booking', 'time slot', 'date'):
            self.assertNotIn(term, text)

    def test_generic_pan_in_each_direction(self):
        from guide_review import reconcile_motion
        base = np.random.default_rng(12).integers(0,256,(420,360,3),dtype=np.uint8)
        for axis, direction, px in [(0,'up',-55),(0,'down',70),(1,'left',-80),(1,'right',80)]:
            item = dict(label='EST. CONTENT '+direction.upper(), raw_flow=direction)
            reconcile_motion(item,base,np.roll(base,px,axis=axis))
            self.assertAlmostEqual(item['net_shift_px'],px,delta=1)
            self.assertFalse(item['reversal'])

    def test_close_direction_is_flagged(self):
        from guide_review import rank_answers
        answers = rank_answers({'a':dict(probabilities={'C':.36,'D':.377,'A':.263})})
        self.assertTrue(answers['a']['review'])
        self.assertAlmostEqual(answers['a']['margin'],.017)

    def test_blank_capture_overrides_events(self):
        from guide_review import blank_frame, skip_reason
        a = np.full((100,100,3),5,dtype=np.uint8)
        self.assertTrue(blank_frame(a))
        a[10:20] = 200
        self.assertFalse(blank_frame(a))
        self.assertEqual(skip_reason(dict(blank_capture=True,click_ms=[100])), 'Black capture')

class VisualBoundary(unittest.TestCase):
    def test_no_click_needed_and_scroll_excluded(self):
        from guide_review import visual_transition
        a = np.zeros((90,60,3),np.uint8)
        for label, top, expected in [('UNCLEAR',0,2),('CONTENT DOWN',0,1),('UNCLEAR',15,1)]:
            b = a.copy()
            b[top:] = 160
            item = dict(page=1,after_page=1,label=label,changed_fraction=.8,
                        minor_shift=False,click_ms=[])
            visual_transition(item,a,b)
            self.assertEqual(item['after_page'], expected)
            self.assertFalse(item['click_ms'])
