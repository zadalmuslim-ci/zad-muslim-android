#!/usr/bin/env python3
"""اختبار عدائى: ٢٠٠ تحريف على نسخة من الشجرة، لازم البوابة تكتشفهم كلهم."""
import os, sys, shutil, random, tempfile, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gate_core as G

random.seed(7)

def make_tree(root):
    os.makedirs(os.path.join(root, 'assets'), exist_ok=True)
    os.makedirs(os.path.join(root, 'books'), exist_ok=True)
    for i in range(1, 61):
        body = '\n'.join(f'سطر {i} كلمة{i} نص{i} محتوى{i}' for i in range(1, 6))
        open(os.path.join(root, 'books', f'b{i:03d}.txt'), 'w', encoding='utf-8').write(body + '\n')
    for j in range(1, 11):
        open(os.path.join(root, 'assets', f'a{j:02d}.js'), 'w', encoding='utf-8').write(f'var a{j}=1;\n')
    open(os.path.join(root, 'Main.kt'), 'w', encoding='utf-8').write(
        'fun load() { val x = "a01.js"; assets.open("a02.js") }\n')
    for j in range(1, 11):
        with open(os.path.join(root, 'Main.kt'), 'a', encoding='utf-8') as f:
            f.write(f'// a{j:02d}.js\n')

def snapshot(root):
    return G.scan(root, code_text=G.code_blob(root))

def mutate(root, kind, i):
    books = sorted(os.listdir(os.path.join(root, 'books')))
    assets = sorted(os.listdir(os.path.join(root, 'assets')))
    if kind == 'del_word':
        p = os.path.join(root, 'books', books[i % len(books)])
        t = open(p, encoding='utf-8').read().split()
        if len(t) > 1: t.pop()
        open(p, 'w', encoding='utf-8').write(' '.join(t) + '\n')
    elif kind == 'del_line':
        p = os.path.join(root, 'books', books[i % len(books)])
        lines = open(p, encoding='utf-8').read().splitlines()
        if len(lines) > 1: lines.pop()
        open(p, 'w', encoding='utf-8').write('\n'.join(lines) + '\n')
    elif kind == 'byte':
        p = os.path.join(root, 'assets', assets[i % len(assets)])
        b = bytearray(open(p, 'rb').read())
        b[0] = (b[0] + 1) % 256
        open(p, 'wb').write(bytes(b))
    elif kind == 'rename_key':
        p = os.path.join(root, 'books', books[i % len(books)])
        os.rename(p, p.replace('.txt', f'_r{i}.txt'))
    elif kind == 'dup_book':
        src = os.path.join(root, 'books', books[i % len(books)])
        shutil.copyfile(src, os.path.join(root, 'books', f'dup{i:03d}.txt'))
    elif kind == 'orphan':
        open(os.path.join(root, 'assets', f'orph{i:03d}.js'), 'w', encoding='utf-8').write('var o=1;\n')

PLAN = [('del_word', 40), ('del_line', 40), ('byte', 40),
        ('rename_key', 30), ('dup_book', 25), ('orphan', 25)]

def main():
    base_dir = tempfile.mkdtemp(prefix='gate_base_')
    make_tree(base_dir)
    base = snapshot(base_dir)
    caught = missed = 0
    missed_names = []
    for kind, n in PLAN:
        for i in range(n):
            work = tempfile.mkdtemp(prefix='gate_mut_')
            shutil.copytree(base_dir, os.path.join(work, 't'))
            root = os.path.join(work, 't')
            mutate(root, kind, i)
            cur = snapshot(root)
            fails = G.compare(base, cur)
            if fails:
                caught += 1
            else:
                missed += 1
                missed_names.append(f'{kind}#{i}')
            shutil.rmtree(work, ignore_errors=True)
    total = caught + missed
    print(f"GATE:    attacks={total} · caught={caught} · missed={missed} · verdict={'PASS' if missed == 0 else 'FAIL'}")
    if missed_names:
        print('  missed:', ', '.join(missed_names[:10]))
    shutil.rmtree(base_dir, ignore_errors=True)
    sys.exit(0 if missed == 0 else 1)

if __name__ == '__main__':
    main()
