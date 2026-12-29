import { useRef, useState } from 'react';
import Box from '@mui/material/Box';
import FormHelperText from '@mui/material/FormHelperText';
import ImageIcon from '@mui/icons-material/Image';
import {
  LinkBubbleMenu,
  MenuButton,
  MenuButtonAddTable,
  MenuButtonBlockquote,
  MenuButtonBold,
  MenuButtonBulletedList,
  MenuButtonEditLink,
  MenuButtonHorizontalRule,
  MenuButtonItalic,
  MenuButtonOrderedList,
  MenuButtonRedo,
  MenuButtonUnderline,
  MenuButtonUndo,
  MenuControlsContainer,
  MenuDivider,
  MenuSelectHeading,
  RichTextEditor as MuiRichTextEditor,
  TableBubbleMenu,
} from 'mui-tiptap';
import type { RichTextEditorRef } from 'mui-tiptap';
import type { RichNode } from '../../cms/api/pages';
import MediaPickerDialog from '../media/MediaPickerDialog';
import { extensions } from './extensions';

export interface RichTextEditorProps {
  /** The document to start from. To show another document, give the editor a new `key`. */
  initial: RichNode;
  onChange: (doc: RichNode) => void;
  /** Accessible name of the text area. */
  label: string;
  /** A validation message from the backend (with its JSON path). */
  error?: string;
}

/** The section body editor (Requirement 9.5). The toolbar has only controls for nodes the backend accepts. */
export default function RichTextEditor({ initial, onChange, label, error }: RichTextEditorProps) {
  const ref = useRef<RichTextEditorRef>(null);
  const [picking, setPicking] = useState(false);
  const insertImage = (mediaId: number) => {
    setPicking(false);
    ref.current?.editor?.chain().focus().insertContent({ type: 'image', attrs: { mediaId } }).run();
  };
  return (
    <Box sx={{ '& .ProseMirror': { minHeight: 120 }, '& .ProseMirror img': { maxWidth: '100%' } }}>
      <MuiRichTextEditor
        ref={ref}
        extensions={extensions}
        content={initial}
        immediatelyRender
        editorProps={{ attributes: { 'aria-label': label, 'aria-multiline': 'true', role: 'textbox' } }}
        onUpdate={({ editor }) => onChange(editor.getJSON() as RichNode)}
        renderControls={() => (
          <MenuControlsContainer>
            <MenuSelectHeading />
            <MenuDivider />
            <MenuButtonBold />
            <MenuButtonItalic />
            <MenuButtonUnderline />
            <MenuDivider />
            <MenuButtonEditLink />
            <MenuDivider />
            <MenuButtonBulletedList />
            <MenuButtonOrderedList />
            <MenuButtonBlockquote />
            <MenuButtonHorizontalRule />
            <MenuButtonAddTable />
            <MenuButton tooltipLabel="Insert image" IconComponent={ImageIcon} onClick={() => setPicking(true)} />
            <MenuDivider />
            <MenuButtonUndo />
            <MenuButtonRedo />
          </MenuControlsContainer>
        )}
        RichTextFieldProps={{ variant: 'outlined' }}
      >
        {() => (
          <>
            <LinkBubbleMenu />
            <TableBubbleMenu />
          </>
        )}
      </MuiRichTextEditor>
      {error && (
        <FormHelperText error role="alert" sx={{ mx: 1.75 }}>
          {error}
        </FormHelperText>
      )}
      <MediaPickerDialog open={picking} onClose={() => setPicking(false)} onPick={(m) => insertImage(m.id)} />
    </Box>
  );
}