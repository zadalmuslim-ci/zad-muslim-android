#!/usr/bin/env python3
"""يقسّم كلاسات تست app على شظايا، كل شظية تخلص قبل سقف الـ45 دقيقة بتاع Gradle.

السبب مقيس: الرن `48994235467` قعد 45م59ث وGradle وقّف الـtask قبل ما يكتب تقارير JUnit،
فطلع الرن بـ«صفر app XML» — يعني 727 تست بلا قياس. الشظية اللي بتخلص في وقتها بتكتب XML،
والـ`FuzzTest` (10000 دورة) بياخد خطوة لوحده بسقف أطول.

الوزن = عدد الـ`@Test` × عدد نسخ الـ`sdk` في `@Config` (كل نسخة بتعيد تشغيل الكلاس).
التوزيع حِرَفي: الأثقل الأول على أخف شظية، فالناتج ثابت مهما اشتغلت.
"""
import argparse
import pathlib
import re
import sys

TEST_ROOT = pathlib.Path('app/src/test/java')
# 10000 دورة × ٢: مش داخل أي شظية، وليه خطوة بسقف أطول.
SEPARATE = {'FuzzTest'}


def inventory():
    items = []
    for path in sorted(TEST_ROOT.rglob('*.kt')):
        text = path.read_text(encoding='utf-8')
        if '@Test' not in text:
            continue
        package = re.search(r'^package\s+([\w.]+)', text, re.M)
        fqcn = (package.group(1) + '.' if package else '') + path.stem
        tests = len(re.findall(r'@Test\b', text))
        sdk = re.search(r'@Config\([^)]*sdk\s*=\s*\[([0-9,\s]+)\]', text)
        variants = len(re.findall(r'\d+', sdk.group(1))) if sdk else 1
        items.append((fqcn, tests * variants, path.stem, tests, variants))
    return items


def split(items, shards):
    bins = [[] for _ in range(shards)]
    loads = [0] * shards
    for item in sorted(items, key=lambda x: (-x[1], x[0])):
        index = loads.index(min(loads))
        bins[index].append(item)
        loads[index] += item[1]
    return bins, loads


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--shards', type=int, default=6)
    parser.add_argument('--out-dir', type=pathlib.Path, required=True)
    opts = parser.parse_args()

    items = inventory()
    separate = [i for i in items if i[2] in SEPARATE]
    sharded = [i for i in items if i[2] not in SEPARATE]
    if not sharded:
        print('::error::no app test class found under %s' % TEST_ROOT)
        return 1
    bins, loads = split(sharded, opts.shards)
    opts.out_dir.mkdir(parents=True, exist_ok=True)
    total = sum(i[1] for i in sharded)
    for number, (bucket, load) in enumerate(zip(bins, loads), 1):
        target = opts.out_dir / ('shard-%d.txt' % number)
        target.write_text('\n'.join(i[0] for i in sorted(bucket)) + '\n', encoding='utf-8')
        print('shard %d: classes=%d weight=%d (%.0f%% of %d)'
              % (number, len(bucket), load, 100.0 * load / total, total))
    print('separate: ' + ', '.join(i[0] for i in separate))
    print('total classes=%d total weight=%d shards=%d' % (len(sharded), total, opts.shards))
    return 0


if __name__ == '__main__':
    sys.exit(main())
